# Procédure Google Play Console — HydroScope 1.0.0

Projet de procédure préparé le 11/12/2026 d'après la documentation Google consultée ce jour-là.
Les intitulés de la console changent régulièrement : en cas d'écart, suivre la console.
**Aucune de ces étapes n'a été réalisée par Claude** : elles demandent ton compte développeur.

Légende : 🧑 = à faire par toi dans la console · 🛠 = déjà préparé dans le code ou les fichiers ·
⏳ = validation administrative de Google (délai) · 💶 = dépense.

## A. Compte développeur

1. 🧑💶 **Créer le compte** sur https://play.google.com/console/signup avec le compte Google qui
   restera propriétaire de l'application. Frais d'inscription uniques : 25 USD (montant à vérifier
   sur la page d'inscription).
2. 🧑 **Type de compte** : « Personnel » (particulier) ou « Organisation » (entreprise avec numéro
   D-U-N-S). Ce choix dépend de ton statut (voir `LEGAL_AND_COSTS.md`) ; il n'est pas modifiable simplement ensuite.
   - ⚠ Compte **personnel** créé après le 13/11/2023 : Google impose un **test fermé avec au moins
     12 testeurs inscrits sans interruption pendant 14 jours** avant de pouvoir demander l'accès à
     la production (étape 22). Prévois tes 12 testeurs (famille, amis, pêcheurs…) avec un compte Google.
3. 🧑⏳ **Vérification d'identité** : pièce d'identité, adresse, téléphone ; vérification de l'appareil
   Android via l'application Play Console. Quelques jours possibles.
4. 🧑 **Coordonnées publiques du développeur** : nom, adresse électronique de contact (affichée sur
   la fiche) : hydroscopedebitsrivieres@gmail.com, la même que dans l'application. Pour un compte qui vend des abonnements dans l'UE, une **adresse physique** est
   affichée publiquement (statut de « commerçant » au sens du règlement européen DSA).

## B. Paiements et fiscalité

5. 🧑 **Profil de paiement** (Console › Configuration › Profil de paiement) : nécessaire pour vendre
   des abonnements. Coordonnées bancaires (IBAN) pour recevoir les versements.
6. 🧑 **Informations fiscales** dans le profil de paiement (formulaire fiscal américain W-8BEN pour
   un résident français, afin d'éviter une retenue à la source ; numéro de TVA si tu en as un).
   Google collecte et reverse la TVA due par les consommateurs de l'UE sur les ventes Google Play.

## C. Création de l'application

7. 🧑 **Créer l'application** : nom « HydroScope », langue par défaut **Français (France) – fr-FR**,
   type « Application », **Gratuite**, acceptation des règles et des lois d'exportation américaines.
8. 🛠 Identifiant de package : **`fr.hydroscope.app`** (définitif dès le premier envoi ; un autre
   identifiant serait une autre application). La console refusera l'envoi s'il est déjà pris.
9. 🧑 **Play App Signing** (signature des applications par Google Play) : accepter. Google conserve
   la clé de signature finale ; toi, tu gardes la **clé d'importation** (voir `SIGNING.md`).

## D. Premier envoi et produits

10. 🛠 L'AAB release est construit par la CI (`[release]` dans un message de commit, ou bouton
    « Run workflow »). 🧑 Il doit être signé avec ta clé d'importation : soit en ajoutant les secrets
    GitHub (`SIGNING.md`), soit en le signant sur ton ordinateur.
11. 🧑 **Envoyer le premier AAB** dans **Tester › Tests internes** › Créer une version. (La console
    n'affiche la section Abonnements qu'après l'envoi d'une version contenant Google Play Billing :
    c'est le cas de HydroScope 1.0.0.)
12. 🧑 **Monétiser › Produits › Abonnements › Créer un abonnement** :
    - ID produit : `hydroscope_premium` (définitif) ; nom : « HydroScope Premium ».
    - Avantages affichés : « Historiques complets », « Statistiques avancées », « Export CSV »,
      « Favoris et alertes sans limite commerciale ».
13. 🧑 **Plan de base `monthly`** : renouvellement automatique, période de facturation 1 mois,
    prix **0,99 EUR** pour la France (TTC ; la console calcule les autres pays, à vérifier ou désactiver).
    Délai de grâce : 7 jours (valeur par défaut conseillée) ; suspension de compte : activée.
14. 🧑 **Plan de base `yearly`** : renouvellement automatique, 1 an, **5,99 EUR** pour la France.
15. 🧑 **Offre `trial-7-days`** sur le plan `yearly` : éligibilité « Acquisition de nouveaux clients –
    n'a jamais eu cet abonnement », phase « Essai gratuit », durée **7 jours**.
16. 🧑 **Activer** l'abonnement, les deux plans de base et l'offre (sinon l'application affiche
    « Les formules ne sont pas encore proposées sur Google Play »).
17. 🧑 Copier la **clé publique de licence** (Monétiser › Configuration de la monétisation › Licences)
    et me la transmettre : elle n'est pas secrète, elle active la vérification de signature des achats.

## E. Tests

18. 🧑 **Testeurs de licence** (Paramètres › Test de licence) : ajouter ton adresse Gmail et celles
    des testeurs. Leurs achats sont fictifs (aucun débit) et les périodes accélérées (un mois = 5 min).
19. 🧑 **Tests de facturation** depuis la piste de test interne, application installée **depuis
    Google Play** (pas l'APK de test) : abonnement mensuel, annuel, essai, annulation, restauration
    après réinstallation, changement de formule, carte refusée (cartes de test). Liste détaillée :
    `RECETTE_V1.md`, section Billing.
20. 🧑 **Contenu de l'application** (Règles › Contenu de l'application) : réponses préparées dans
    `PLAY_DECLARATIONS.md` (sécurité des données, publicités, accès, classification, public cible…).
21. 🧑 **Test fermé** (Tester › Tests fermés) : créer une piste, inviter les 12 testeurs (liste
    d'adresses ou groupe Google), leur envoyer le lien d'inscription, puis attendre **14 jours**
    consécutifs.

## F. Publication

22. 🧑⏳ **Demander l'accès à la production** (Tableau de bord) après les 14 jours : questionnaire sur
    le test fermé (retours obtenus, corrections faites).
23. 🧑⏳ **Soumettre** une version de production (même AAB ou plus récent) avec la fiche
    (`PLAY_LISTING.md`), pays : France (puis éventuellement autres pays francophones).
    Examen Google : de quelques heures à plusieurs jours.
24. 🧑 **Publier** (publication gérée possible : tu choisis le moment après validation).
25. 🛠🧑 **Mises à jour** : modifier `VERSION` (ex. 1.0.1 → versionCode 10001, toujours croissant),
    construire l'AAB signé avec la **même clé d'importation**, l'envoyer dans une piste, puis en production.

## Ce que je peux faire / ce que tu dois faire

| Je peux (code, fichiers) | Tu dois (compte, console, administratif) |
|---|---|
| Code Billing, écrans, limites, tests automatisés | Créer et payer le compte développeur |
| AAB release non signé, vérifications R8 | Créer la clé d'importation et la garder en sécurité |
| Textes de fiche, déclarations préparées, politique et conditions | Compléter tes informations légales et de contact |
| Liste de recette | Créer produit, plans, offre ; tester les vrais achats |
| | Recruter 12 testeurs ; demander l'accès production ; publier |
