# Checklist Google Play

| Élément | État |
|---|---|
| Compte développeur Google Play (25 $ une fois) | À créer par le propriétaire |
| Identifiant `fr.hydroscope.app` disponible | À vérifier dans la Play Console |
| Cible API : Android 16 (API 36) minimum pour les nouvelles apps et mises à jour depuis le 31/08/2026 | OK : targetSdk 37 |
| Clé de signature (keystore) générée et sauvegardée hors du dépôt | À faire |
| Secrets GitHub `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | À ajouter (la CI publie alors une Release signée APK + AAB) |
| Play App Signing | À activer à la première mise en ligne |
| Politique de confidentialité en ligne (URL publique) | Texte prêt (PRIVACY_POLICY.md), hébergement à prévoir |
| Formulaire « Sécurité des données » | Aucune donnée collectée ni partagée ; connexions directes aux services publics |
| Classification du contenu | À remplir (aucun contenu sensible) |
| Fiche : titre, description courte et longue, captures, icône 512 px, bannière 1024 × 500 | À faire (icône actuelle provisoire) |
| Mention « non officiel » dans la description | À faire |
| Tests internes puis tests fermés (exigence Google pour les nouveaux comptes personnels) | À planifier |
| Abonnements (Play Billing) | Phase 5, non commencé |
