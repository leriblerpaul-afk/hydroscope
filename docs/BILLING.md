# Abonnement HydroScope Premium — architecture et fonctionnement

Document de référence (cahier des charges V1.0, § 32 à § 38). Mis à jour le 11/12/2026.

## Produit Google Play

| Élément | Identifiant | Réglage dans la Play Console |
|---|---|---|
| Abonnement | `hydroscope_premium` | « HydroScope Premium » |
| Plan de base mensuel | `monthly` | 0,99 € TTC (France), renouvellement automatique, période 1 mois |
| Plan de base annuel | `yearly` | 4,99 € TTC (France), renouvellement automatique, période 1 an (prix fixé par le propriétaire le 16/12/2026, au lieu de 5,99 €) |
| Offre d'essai | `trial-7-days` | Sur le plan `yearly`, phase gratuite de 7 jours, éligibilité « nouveaux clients » |

Ces identifiants sont écrits dans `core/model/.../premium/Premium.kt` (`PremiumOffer`). Ils ne doivent
plus changer une fois le produit créé dans la Play Console.

Les prix affichés dans l'application viennent **exclusivement** de Google Play (`ProductDetails`) :
prix formaté, devise, période. L'économie de l'offre annuelle (« Près de 58 % ») et l'équivalent
mensuel (« environ 0,42 €/mois ») sont **calculés** à partir de ces prix ; si Google Play ne répond
pas, aucun prix n'est affiché. L'essai n'apparaît que si Google Play renvoie l'offre `trial-7-days`
pour ce compte (Google Play ne renvoie que les offres auxquelles l'utilisateur a droit).

## Bibliothèque

Google Play Billing Library **9.1.0** (`com.android.billingclient:billing`), version stable
documentée par Google au 11/12/2026 (exigence Google Play : version 8 ou plus récente).

## Cycle de vie (fichier `app/.../premium/PlayBillingGateway.kt`)

| Étape | Mise en œuvre |
|---|---|
| Initialisation | `BillingClient` avec `enablePendingPurchases(...)` et `enableAutoServiceReconnection()` |
| Produits, plans, offres | `queryProductDetailsAsync` → plans de base et offres éligibles |
| Achat | `launchBillingFlow` avec le jeton de l'offre choisie |
| Paiement en attente | état « Paiement en attente » : **aucun droit Premium**, aucun acquittement |
| Acquittement | `acknowledgePurchase` seulement pour un achat confirmé et non acquitté ; réessayé à chaque actualisation (idempotent) |
| Restauration | `queryPurchasesAsync(SUBS)` au démarrage, à chaque retour au premier plan (au plus une fois par minute), après un achat, et par le bouton « Restaurer mes achats » |
| Abonnement suspendu | `includeSuspendedSubscriptions(true)` : état « suspendu », aucun droit |
| Expiration, remboursement, révocation | l'abonnement n'est plus renvoyé par Google Play : retour à la version gratuite à la vérification suivante |
| Changement de formule | `SubscriptionUpdateParams` avec l'ancien jeton : annuel payé tout de suite, temps restant ajouté (`CHARGE_FULL_PRICE`) ; mensuel facturé à la fin de la période payée (`WITHOUT_PRORATION`). Ce sont les deux seuls modes acceptés par Google entre formules d'un même abonnement. Google Play affiche prix, date d'effet et traitement de la période payée avant validation |
| Annulation par l'utilisateur, erreurs | messages clairs, rien n'est facturé ni débloqué |
| Signature | si la clé publique de licence est fournie (`PLAY_LICENSE_KEY`), chaque achat est vérifié (RSA-SHA1) ; un achat mal signé est ignoré |

## Droits (fichier `app/.../premium/PremiumManager.kt`)

Règle unique `Entitlement.resolve` (testée dans `core/model`) :

- abonnement confirmé par Google Play → Premium ;
- gratuit, paiement en attente, suspendu → version gratuite ;
- Google Play injoignable (ou vérification en cours) → droits de la **dernière vérification réussie**,
  seulement si elle date de **moins de 7 jours**. Cette tolérance technique n'est pas la période de
  grâce de Google Play ; elle n'est jamais prolongée par une préférence locale.

Le fichier local `premium/etat.json` (exclu de la sauvegarde Android) garde : résultat et date de
la dernière vérification, formule achetée depuis ce téléphone, favoris et alertes choisis comme
actifs. Il ne constitue jamais une preuve d'achat.

Sans serveur, l'application ne connaît **pas** de façon fiable : la date de fin d'accès, la
période d'essai en cours, la période de grâce, la formule d'un achat fait sur un autre appareil.
L'écran de statut renvoie alors vers Google Play au lieu d'afficher une estimation.

## Architecture A (retenue pour la V1.0) : intégration directe

- Aucun serveur, aucun coût d'infrastructure, aucune donnée personnelle chez l'éditeur.
- Restauration et expiration fiables via Google Play (achats actifs interrogés régulièrement).
- **Limite** : la vérification se fait sur le téléphone. Un téléphone modifié (rooté) peut
  falsifier la réponse ; la vérification de signature réduit ce risque sans l'éliminer. Ce n'est
  **pas** équivalent à une vérification côté serveur.

## Architecture B (optionnelle) : petit serveur de validation

- Un service (par exemple Cloudflare Workers ou Google Cloud Run, offres gratuites) reçoit le jeton
  d'achat, interroge la Google Play Developer API avec un compte de service, et renvoie l'état réel
  (date d'expiration, essai, grâce, remboursement). Les notifications en temps réel (RTDN, Pub/Sub)
  peuvent mettre à jour les états.
- Avantages : vérification non falsifiable, date de fin d'accès fiable, meilleure gestion des remboursements.
- Coûts : nuls dans les quotas gratuits pour quelques milliers d'abonnés, mais **nécessite des
  comptes à ton nom** (Google Cloud avec compte de service lié à la Play Console, hébergeur du
  service) ; certaines offres demandent une carte bancaire même pour l'usage gratuit.
- La clé du compte de service reste **sur le serveur**, jamais dans l'APK ni sur GitHub.
- Le code de l'application est prêt à l'accueillir (`BillingGateway` : une étape de validation
  serveur s'insère avant l'octroi des droits).

**Décision de l'éditeur (11/12/2026) : architecture A pour la V1.0.** Passage à B envisageable
plus tard si la fraude ou les remboursements le justifient.

## Tests

- `core/model` : `PremiumTest` (limites, cache 7 jours, paiement en attente, suspension, sélection
  des favoris actifs), `PurchaseSignatureTest`, `HistoryWindowTest`.
- `app` : `PremiumScreenTest` avec un **faux Google Play réservé aux tests** (prix fictifs), pour
  vérifier l'affichage et le passage Free → Premium.
- Achat réel : uniquement par les testeurs de licence de la Play Console (piste de test interne),
  voir `docs/PLAY_CONSOLE_PROCEDURE.md`. Aucun achat réel n'a été testé à ce jour.
