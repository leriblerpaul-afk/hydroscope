# Déclarations Google Play (rubrique « Contenu de l'application »)

Réponses proposées d'après le comportement réel du code au 11/12/2026 (HydroScope 1.0.0).
**À relire par toi avant de valider** : tu restes responsable de ces déclarations.

## Politique de confidentialité
URL publique HTTPS obligatoire. Le texte est prêt (`app/src/main/assets/legal/confidentialite.md`,
aussi lisible dans l'application : Explorer › À propos). 🧑 Il faut compléter tes coordonnées puis le
publier sur une page publique (par exemple Google Sites gratuit, ou GitHub Pages si le dépôt est public).

## Publicités
« Non, mon application ne contient pas de publicités. » (aucun SDK publicitaire.)

## Accès à l'application
« Toutes les fonctionnalités sont disponibles sans accès spécial » — il n'y a pas de connexion.
Préciser : « Les fonctions Premium s'obtiennent par un abonnement Google Play ; les testeurs de
licence peuvent s'abonner sans frais. »

## Sécurité des données (Data safety)
Bibliothèques auditées : AndroidX, Compose, Room, WorkManager, OkHttp, kotlinx, Google Play
Billing. Aucun SDK d'analyse, de publicité ou de rapport de plantage.

- **Données collectées** (au sens Google : transmises hors de l'appareil à l'éditeur ou à un tiers) :
  proposition « Aucune donnée collectée », car :
  - favoris, alertes, réglages, état d'abonnement : stockés uniquement sur l'appareil ;
  - les requêtes vers Hub'Eau, Vigicrues, VigiEau et l'IGN ne transmettent que l'adresse IP et la
    zone de carte consultée, sans identifiant (Google considère ces requêtes comme nécessaires au
    fonctionnement ; à confirmer à la lecture de l'aide « Sécurité des données ») ;
  - les achats sont traités par Google Play, qui n'est pas un tiers au sens de ce formulaire pour
    son propre système de facturation ;
  - le rapport de plantage et les messages « Nous contacter » ne partent que si l'utilisateur les
    envoie lui-même depuis sa propre messagerie (l'application ne transmet rien elle-même).
- **Données partagées** : aucune.
- **Chiffrement en transit** : oui (HTTPS uniquement).
- **Suppression des données** : pas de compte ; tout est supprimé en désinstallant l'application.

## Classification du contenu
Questionnaire IARC : catégorie « Référence, actualités ou éducation » ; aucune violence, sexualité,
langage grossier, substance, jeu d'argent ; pas d'échange entre utilisateurs ; achats numériques
(abonnement) : **oui**. Classement attendu : PEGI 3 / tout public.

## Public cible et contenu
Tranches d'âge : 18 ans et plus (proposé, car l'application comporte un abonnement et n'est pas
conçue pour les enfants). Pas d'attrait particulier pour les enfants.

## Applications d'actualités / gouvernementales
- Application d'actualités : **non**.
- Application gouvernementale : **non**. HydroScope n'est pas éditée par un organisme public ; la
  fiche et l'application le disent explicitement.

## Permissions
- `INTERNET`, `ACCESS_NETWORK_STATE` : données publiques.
- `POST_NOTIFICATIONS` : alertes de seuil, demandée à la création d'une alerte.
- `com.android.vending.BILLING` : ajoutée par Google Play Billing.
- `ACCESS_COARSE_LOCATION` (depuis 1.1.2) : position approximative, demandée seulement à l'appui sur
  « Stations près de moi » ; utilisée sur l'appareil pour trier les stations, jamais conservée ni
  transmise. Sécurité des données : rien à déclarer comme « collecté » (traitement uniquement sur
  l'appareil), la réponse « Aucune donnée collectée » reste valable.
- Aucune permission de contacts, de stockage, d'appareil photo ni de micro.
- Aucune tâche de premier plan (« foreground service ») : les alertes utilisent WorkManager.

## Fonctions financières
« Mon application ne propose aucune fonctionnalité financière. »

## Santé
Aucune fonctionnalité de santé.

## Statut de commerçant (UE)
🧑 Vendre des abonnements fait généralement de toi un « commerçant » au sens du droit européen :
nom, adresse, téléphone et e-mail affichés publiquement sur la fiche. À déclarer selon ta situation
(voir `LEGAL_AND_COSTS.md`).
