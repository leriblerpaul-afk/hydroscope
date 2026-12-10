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
- **Radar Météo-France** : mis de côté le 10/12/2026 (retiré de l'application). Si repris :
  serveur Oracle gratuit, décision du propriétaire du 10/12/2026.
  Relais `tools/radar-relay` sur une machine « Always Free » d'Oracle Cloud (VM.Standard.E2.1.Micro,
  1 Go) : 1 requête Météo-France toutes les 5 min (≈ 8 700/mois, quota public 50/min), images PNG
  servies en HTTPS par Caddy. Coût visé : 0 €. Oracle demande une carte bancaire pour vérifier
  l'identité ; seuls les services au-delà de l'offre Always Free seraient facturés, et le compte
  gratuit ne permet pas d'en créer sans passage volontaire à une offre payante (ne jamais le faire
  automatiquement). Limite connue : Oracle peut récupérer une machine gratuite jugée inactive
  (7 jours sous 20 % de processeur et de réseau) ; il suffit alors de la recréer avec le même
  script (≈ 10 min). L'application signale toute image de plus de 30 min.
  Rejetés : RainViewer (usage personnel et éducatif seulement), relais GitHub Actions (conditions
  d'utilisation de GitHub), serveur payant.
- **Alertes en arrière-plan** : calculées sur le téléphone (WorkManager), sans serveur de
  notifications. Des notifications serveur (phase 7) impliqueraient un hébergement.
- **Abonnements Premium** : Google Play Billing ; la vérification sécurisée des achats demande un
  serveur ou une fonction (coût à évaluer en phase 5).
