# Déploiement continu — Cloudflare Workers (Frontend) & Cloudflare Tunnel (Backend)

> **Statut de mise en ligne** : `EN ATTENTE DNS (babycrash.fr Active sur Cloudflare)`  
> Toute la configuration CI/CD et Cloudflare est prête dans le dépôt. Les tests en ligne de `https://rplace.babycrash.fr` et du tunnel `https://api-rplace.babycrash.fr` doivent être exécutés dès que la zone `babycrash.fr` passe au statut **Active** sur Cloudflare.

---

## 1. Architecture cible

| Composant | Hébergement / Exposition | URL / Cible | Fichier de référence |
|---|---|---|---|
| **Frontend** (Vue 3 + Vite) | Cloudflare Workers (**Static Assets**, mode SPA) | `https://rplace.babycrash.fr` | [`frontend/rplace-client/wrangler.jsonc`](../frontend/rplace-client/wrangler.jsonc) |
| **CI/CD Frontend** | GitHub Actions (`deploy-frontend` sur `push` vers `main`) | Build avec `VITE_API_URL=https://api-rplace.babycrash.fr/` et `VITE_WS_URL=wss://api-rplace.babycrash.fr/ws` | [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) |
| **Backend** (Spring Boot 3 / Java 17) | Local (`http://localhost:8080/`) exposé via **Cloudflare Tunnel** (`cloudflared`) | `https://api-rplace.babycrash.fr` (REST + WS natif `wss://api-rplace.babycrash.fr/ws`) | `backend/.env` *(local, non commité)* |
| **Base de données** (MariaDB) | Serveur distant | `185.207.226.14:3306/qliptx_babycras_db` | `backend/.env` *(local, non commité)* |

> **Note sur les URLs frontend** : [`frontend/rplace-client/src/config/env.ts`](../frontend/rplace-client/src/config/env.ts) supprime automatiquement le `/` final de `VITE_API_URL` (`.replace(/\/+$/, '')`), donc `VITE_API_URL=https://api-rplace.babycrash.fr/` fonctionne sans double slash sur les appels `/api/...`.

---

## 2. Secrets GitHub Actions requis

Dans **GitHub → Settings → Secrets and variables → Actions**, créer les deux secrets suivants pour le job `deploy-frontend` (`cloudflare/wrangler-action@v3`) :

1. **`CLOUDFLARE_API_TOKEN`** : jeton API Cloudflare (API Token) disposant au minimum des permissions :
   - `Account` → `Workers Scripts` → `Edit`
   - `Zone` → `Workers Routes` → `Edit` (sur la zone `babycrash.fr`)
   - `Account` → `Account Settings` → `Read` (recommandé pour Wrangler)
2. **`CLOUDFLARE_ACCOUNT_ID`** : identifiant du compte Cloudflare (visible dans le dashboard Cloudflare → *Workers & Pages* ou dans l'URL du compte).

---

## 3. Configuration du backend local (`backend/.env`, non commité)

Vérifier que `backend/.env` (ignoré par `.gitignore`) contient les paramètres suivants (en conservant vos identifiants et `JWT_SECRET` existants sans jamais les commiter) :

```env
DB_URL=jdbc:mariadb://185.207.226.14:3306/qliptx_babycras_db
APP_CORS_ALLOWED_ORIGINS=https://rplace.babycrash.fr,http://localhost:5173
```

Démarrage du backend local :

```bash
cd backend
docker compose up -d --build
```

*(Ou en exécution Java directe avec JDK 17 + variables d'environnement chargées depuis `backend/.env` sur `http://localhost:8080`.)*

---

## 4. Mise en place de Cloudflare Tunnel (`cloudflared`)

> **État local constaté le `2026-12-01`** : `cloudflared` n'est pas encore installé sur le poste Windows (`Get-Command cloudflared` absent).  
> **Sécurité** : Ne **jamais** commiter les fichiers générés dans `~/.cloudared/` (`cert.pem`, `<TUNNEL_ID>.json`, `config.yml` contenant vos chemins locaux/IDs de credentials).

### 4.1 Installation de `cloudflared`

- **Windows (PowerShell)** :
  ```powershell
  winget install --id Cloudflare.cloudflared
  cloudflared --version
  ```
- **Linux (Debian / Ubuntu)** :
  ```bash
  curl -L https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64.deb -o cloudflared.deb
  sudo dpkg -i cloudflared.deb
  cloudflared --version
  ```
- **macOS** :
  ```bash
  brew install cloudflared
  ```

### 4.2 Authentification et création du tunnel

*(À exécuter une fois la zone `babycrash.fr` passée en statut **Active** sur Cloudflare.)*

1. Authentifier la machine auprès du compte Cloudflare (sélectionner la zone `babycrash.fr` dans le navigateur) :
   ```bash
   cloudflared tunnel login
   ```
2. Créer le tunnel nommé `rplace-backend` :
   ```bash
   cloudflared tunnel create rplace-backend
   ```
   Relever l'identifiant `<TUNNEL_ID>` affiché (un fichier `<TUNNEL_ID>.json` est créé dans `~/.cloudared/`).
3. Associer le sous-domaine DNS `api-rplace.babycrash.fr` au tunnel :
   ```bash
   cloudflared tunnel route dns rplace-backend api-rplace.babycrash.fr
   ```

### 4.3 Fichier de configuration `~/.cloudared/config.yml` (hors dépôt Git)

Créer `~/.cloudared/config.yml` (sur Windows : `C:\Users\<USER>\.cloudared\config.yml`) :

```yaml
tunnel: <TUNNEL_ID>
credentials-file: /chemin/vers/.cloudared/<TUNNEL_ID>.json

ingress:
  - hostname: api-rplace.babycrash.fr
    service: http://localhost:8080
  - service: http_status:404
```

> **WebSocket (`/ws`)** : `cloudflared` relaie nativement les upgrades HTTP → WebSocket (`wss://api-rplace.babycrash.fr/ws` → `ws://localhost:8080/ws`) sans configuration additionnelle lorsque le service pointe vers `http://localhost:8080`.

### 4.4 Lancement du tunnel

```bash
cloudflared tunnel run rplace-backend
```

---

## 5. Checklist de validation après activation DNS (`babycrash.fr` = `Active`)

1. **Vérifier le statut de la zone** `babycrash.fr` : `Active` dans le dashboard Cloudflare.
2. **Démarrer le backend local** (`http://localhost:8080/`) avec `APP_CORS_ALLOWED_ORIGINS=https://rplace.babycrash.fr,http://localhost:5173`.
3. **Lancer le tunnel** (`cloudflared tunnel run rplace-backend`) et tester l'endpoint de santé public :
   ```bash
   curl -i https://api-rplace.babycrash.fr/actuator/health
   ```
   *(Attendu : HTTP `200` avec `{"status":"UP"}`.)*
4. **Déployer le frontend** : merger la PR vers `main` (ou déclencher le workflow `CI` sur `main` après ajout de `CLOUDFLARE_API_TOKEN` et `CLOUDFLARE_ACCOUNT_ID`).
5. **Tester l'application en ligne** sur `https://rplace.babycrash.fr` :
   - Chargement SPA (HTML + assets + sprites `building/*.png`).
   - Appels REST CORS vers `https://api-rplace.babycrash.fr/api/pixels` et `/api/config/rplace` (aucune erreur CORS dans la console navigateur).
   - Connexion WebSocket STOMP vers `wss://api-rplace.babycrash.fr/ws` (après authentification) et placement d'un pixel en temps réel.
