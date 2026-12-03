# Console — launcher Android façon console

Launcher plein écran pour jouer à la manette : carrousel de tuiles rondes, cloud gaming,
streaming PC (Moonlight, Steam Link…) et jeux Android. Optimisé pour l'Asus Zenfone 8
(plein écran sous la caméra, 120 Hz, fonds noirs pour l'OLED), mais s'adapte aux autres écrans.

## Obtenir l'APK (sans rien installer sur ton PC)

1. Crée un dépôt sur GitHub (privé si tu veux) et envoies-y tout le contenu de ce dossier.
2. Onglet **Actions** → « Construire l'APK » se lance tout seul (ou bouton *Run workflow*).
3. Quand c'est vert, ouvre le run → en bas, **Artifacts** → `Console-APK` → tu récupères un zip avec l'APK.
4. Sur le téléphone : installe l'APK (autoriser les sources inconnues), puis dans
   Paramètres de l'appli > Général > « Définir comme écran d'accueil ».

Avec Android Studio, tu peux aussi simplement ouvrir le dossier et faire *Run*.

## Manette

- A : lancer · B : retour · X : détails · Y : menu rapide · L1/R1 : onglets · Start : paramètres
- Tout se change dans Paramètres > Manette (choisis l'action, puis appuie sur le bouton voulu).
- Option « Couper le tactile quand une manette est connectée » : appui long (1,5 s) sur Select pour
  réactiver le tactile temporairement.

## Thèmes depuis GitHub

Le dossier `themes-repo/` est un exemple de dépôt de thèmes : mets-le dans un dépôt à part
(par ex. `console-themes`), puis colle l'adresse « raw » de son `index.json` dans
Paramètres > Général. Paramètres > Thèmes > « Actualiser le catalogue » affiche alors les thèmes,
et un clic les télécharge et les applique.

Champs d'un thème : `id`, `name`, `author`, `background`, `surface`, `accent`, `text`
(couleurs `#RRGGBB` ou `#AARRGGBB`), `tileShape` (`circle`, `rounded`, `square`), `tileFill`,
`tileAlpha` (0 à 1, pour l'effet verre), `borderWidth`, `borderColor`, `animatedBackground`,
`backgroundImage` (URL d'une image, téléchargée à l'installation).
