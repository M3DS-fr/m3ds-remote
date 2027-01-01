# M3DS Remote

Télécommande gratuite et **sans publicité** pour TV Android et Google TV (Player Freebox Pop, box et TV sous Android TV…).

Une appli **M3DS**, gratuite et open source (licence MIT).

[![Offrir un café à M3DS sur Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/m3dslab)

## Fonctions

- Marche/veille, pavé directionnel + OK, Retour, Accueil
- Flèches maintenues : un appui long garde la touche enfoncée sur la TV, comme la vraie télécommande (le curseur des navigateurs accélère)
- Pavé tactile par balayage, au choix à la place de la croix : glisse pour te déplacer, touche pour OK (aucune appli à installer sur la TV)
- Pavé tactile « mode maintenu » : tant que le doigt glisse, la flèche reste enfoncée sur la TV (le curseur des navigateurs file), relâchée dès que le doigt s'arrête ou change de direction
- Souris Bluetooth (essai, Android 9 ou plus) : le téléphone s'appaire à la TV comme une vraie souris et déplace le curseur. Active seulement quand son écran est affiché
- Accès rapide au choix au-dessus de la navigation : tuiles, boutons multimédias (précédent, retour rapide, lecture/pause, avance rapide, suivant) ou rien
- Volume +/− (appui long = répétition), sourdine, chaînes +/−
- Pavé numérique, touches TV et Menu, lecture/pause
- Clavier : sélectionne le champ sur la TV avec OK, puis écris sur le téléphone. Mode touches automatique pour les TV qui n'acceptent pas le texte direct (Freebox Pop) : lettres sans accents, en minuscules ; mode direct, accents compris, sur les autres
- Tuiles de raccourcis personnalisables (Netflix, YouTube, myCANAL, Prime Video, Disney+ ou n'importe quelle appli)
- Boutons TV et Menu configurables : une touche, une appli (par exemple OQEE) ou un lien
- Bouton marche : si le Player est en veille, l'appui est gardé et envoyé dès qu'il répond
- Option « Ouvrir les applis avec M3DS Launcher » : pour les Player (comme le Freebox Pop) qui n'ouvrent pas les applis par le lien `market://launch`
- Si le Player refuse un lien, un message clair s'affiche au lieu de déconnexions à répétition
- Détection automatique des TV du réseau
- Thème clair, sombre (automatique selon le téléphone) ou Néon, avec 3 couleurs d'accent
- Réglages rangés par rubriques : Disposition, Comportement (flèches et pavé maintenus, vibration, écran allumé), Boutons TV et Menu, Applis et tuiles, Télévision, Apparence, À propos
- Test « souris Bluetooth » (À propos) : vérifie si ton téléphone peut servir de vraie souris pour la TV
- Aucune pub, aucun compte, aucune donnée envoyée sur Internet : l'appli parle seulement à ta TV, sur ton réseau local

## Compatibilité

- Fonctionne avec les appareils sous **Android TV ou Google TV** : Player Freebox Pop, TV Sony, Philips, TCL, Hisense…, Chromecast avec Google TV, Nvidia Shield, box Android TV d'autres opérateurs.
- **Non compatible** avec les décodeurs Orange (TV UHD, TV 6), qui ne sont pas sous Android TV.
- Téléphone : Android 8.0 ou plus récent.

## Installer

1. Sur ton téléphone Android (8.0 ou plus récent), télécharge le fichier `.apk` de la dernière version dans **[Releases](../../releases)**.
2. Ouvre-le. Android demande d'autoriser l'installation depuis ton navigateur ou ton gestionnaire de fichiers : accepte.
3. Si Play Protect affiche « Application inconnue », touche **Plus de détails › Installer quand même**. C'est normal pour une appli qui ne vient pas du Play Store.

## Premier lancement

1. Le téléphone et la TV doivent être sur le **même réseau Wi-Fi**.
2. Les Réglages s'ouvrent sur la rubrique Télévision : touche ta TV dans la liste, puis **Enregistrer**. Si elle n'apparaît pas, saisis son adresse IP (sur la TV : Paramètres › Réseau).
3. Touche **Appairer** : un code à 6 caractères s'affiche sur la TV. Saisis-le et valide.

L'appairage ne se fait qu'une fois.

## Compiler soi-même

Ouvre le dossier avec Android Studio, puis **Run ▶** ou **Build › Build APK(s)** : tu obtiens une version de développement, « M3DS Remote essai », qui s'installe à côté de l'appli normale. Pour un APK signé, copie `keystore.properties.exemple` en `keystore.properties` et remplis-le, ou utilise **Build › Generate Signed App Bundle / APK**.

## Soutenir M3DS

M3DS Remote est gratuite et le restera. Si elle te rend service, tu peux **[offrir un café à M3DS sur Ko-fi](https://ko-fi.com/m3dslab)** : le bouton est aussi dans l'appli (tasse en haut de l'écran, et dans les Réglages).

Retrouve M3DS sur [linktr.ee/maker3dservices](https://linktr.ee/maker3dservices).

## Bon à savoir

Freebox Player Pop : en veille profonde, le Player coupe son réseau et ne peut pas être rallumé depuis le téléphone. Pour qu'il reste joignable, désactive-la dans Paramètres › Préférences relatives à l'appareil › Paramètres avancés › Économie d'énergie › Veille profonde.

L'appli utilise le protocole de télécommande d'Android TV (ports 6466 et 6467), le même que la télécommande officielle de Google. M3DS Remote n'est affiliée ni à Google, ni à Free, ni aux services cités. Les noms des applis sont ceux de leurs propriétaires respectifs.
