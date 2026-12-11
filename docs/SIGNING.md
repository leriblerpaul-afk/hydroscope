# Signature de HydroScope (clé d'importation)

Avec Play App Signing, Google signe l'application distribuée. Toi, tu signes les envois avec une
**clé d'importation** (upload key) qui doit rester **la même** pour toutes les mises à jour
(en cas de perte, Google permet de la réinitialiser, avec un délai).

## Créer la clé (une seule fois, sur ton ordinateur)

Avec Android Studio : Build › Generate Signed App Bundle › Create new… ; ou en ligne de commande (JDK) :

```
keytool -genkeypair -v -keystore hydroscope-upload.jks -alias hydroscope -keyalg RSA -keysize 4096 -validity 10000
```

## Sauvegarde

- Conserver `hydroscope-upload.jks` **et** les deux mots de passe dans au moins deux endroits sûrs
  (gestionnaire de mots de passe + clé USB chiffrée, par exemple).
- **Jamais** dans Git, ni dans un message, ni dans un document partagé.

## Faire signer par la CI (facultatif)

Dans GitHub › dépôt › Settings › Secrets and variables › Actions, créer :
`KEYSTORE_BASE64` (contenu du fichier encodé : `base64 -w0 hydroscope-upload.jks`), `KEYSTORE_PASSWORD`,
`KEY_ALIAS` (`hydroscope`), `KEY_PASSWORD`. La CI construit alors APK et AAB signés pour chaque
nouvelle valeur de `VERSION` (GitHub Release en pré-version). Les secrets ne sont jamais affichés.

## Clé publique de licence (différente, non secrète)

Pour la vérification des achats : variable `PLAY_LICENSE_KEY` (secret ou variable GitHub, ou
`playLicenseKey` dans `gradle.properties` local). Voir `BILLING.md`.
