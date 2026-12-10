# Coûts

Relevé du 10/12/2026. Rien n'est activé automatiquement ; aucune dépense n'est engagée sans
décision explicite.

## Services utilisés aujourd'hui

| Service | Usage | Coût obligatoire | Quota / limite connue | Risque de facturation |
|---|---|---|---|---|
| Hub'Eau Hydrométrie | Toutes les mesures | 0 € | Limite d'appels **non documentée**, pas d'engagement de disponibilité | Aucun (service public gratuit). Risque : blocage si usage abusif |
| Vigicrues (services JSON/GeoJSON) | Vigilance, prévisions | 0 € | Non documenté | Aucun. Risque : changement de format sans préavis |
| GitHub (dépôt privé, offre Free) | Code, CI, APK | 0 € | Actions : crédit de 12 $/mois (≈ 2 000 min Linux à 0,006 $/min), 500 Mo d'artefacts, 10 Go de cache | Sans moyen de paiement, les builds s'arrêtent une fois le crédit épuisé : pas de facture |
| Google Play Console | Publication (plus tard) | 25 $ une fois | — | Commission sur abonnements (15 % pour un abonnement, à vérifier au moment de l'activation) |

## Consommation estimée

- Un build CI complet : environ 8 à 12 minutes (à mesurer sur les premiers runs) ;
  200 pushs/mois resteraient sous le crédit gratuit.
- L'application interroge directement Hub'Eau depuis chaque téléphone : aucun serveur à payer.
  Mesures incrémentales, cache local, concurrence bornée (3 requêtes simultanées), retries
  espacés : la charge par utilisateur reste faible (quelques requêtes par fiche consultée).

## Limites et seuils de migration

- **Charge sur Hub'Eau** : si l'audience dépasse quelques milliers d'utilisateurs actifs par jour,
  contacter Hub'Eau avant toute chose, puis envisager un cache mutualisé (CDN ou petit serveur) pour
  le référentiel et la vigilance.
- **Radar Météo-France** : impossible sans clé secrète. Options : relais GitHub Actions (gratuit
  mais fragile, limité par le crédit Actions et par les conditions d'utilisation de Météo-France),
  petit serveur (≈ 5 à 10 €/mois), ou abandon du radar. Décision à prendre avant la phase 4.
- **Alertes en arrière-plan** : calculées sur le téléphone (WorkManager), sans serveur de
  notifications. Des notifications serveur (phase 7) impliqueraient un hébergement.
- **Abonnements Premium** : Google Play Billing ; la vérification sécurisée des achats demande un
  serveur ou une fonction (coût à évaluer en phase 5).
