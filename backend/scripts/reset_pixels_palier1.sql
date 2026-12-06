-- Script de migration manuelle avant déploiement du Palier 1 (Carte à Biomes & Capitales)
-- À exécuter avec le serveur backend arrêté, puis redémarrer l'application afin que
-- DatabaseInitService régénère les 10 000 pixels (100x100) avec leur biome déterministe.
TRUNCATE TABLE pixels;
