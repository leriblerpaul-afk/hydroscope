# Historique des versions

## 1.1.4 (en préparation)

- Premium : le changement de formule (mensuel ↔ annuel) n'affiche plus d'erreur Google Play. Entre deux
  formules du même abonnement, Google n'accepte que `CHARGE_FULL_PRICE` et `WITHOUT_PRORATION` ;
  l'application demandait `WITH_TIME_PRORATION` et `DEFERRED`.

## 1.1.3 (28/12/2026)

- Fiche station : les mesures en direct s'affichent de nouveau pour une station jamais consultée.
  Hub'Eau refuse une demande de plus de 30 jours, même de quelques secondes ; l'application
  demandait exactement 30 jours. Elle demande maintenant 30 jours moins une heure.

## 1.1.2 (21/12/2026)

- Accueil : noms des tronçons Vigicrues en vigilance (champ `LbEntCru`, lu quelle que soit la
  casse) ; un appui ouvre la carte avec la vigilance affichée et le tronçon cadré.
- Accueil vide : bouton « Stations près de moi » (position approximative, demandée à l'appui,
  calcul sur le téléphone à partir du référentiel enregistré, jamais envoyée).
- Fiche station : « Saison : calcul en cours… » pendant le chargement de l'historique.
- Cartes fantômes animées pendant les chargements ; « tirer pour actualiser » sur l'accueil et
  les fiches station ; ouverture des fiches par léger zoom ; bandeau « Hors connexion ».
- Code : écran Carte découpé (MapViewModel.kt, MapClusters.kt).

## 1.1.1 (19/12/2026)

- Accueil : bandeau « Une nouvelle version de HydroScope est disponible » avec un bouton « Mettre à
  jour », quand Google Play propose une version plus récente (appli installée depuis Google Play).
- Alertes et Explorer › Réglages : la carte « Alertes appli fermée » est toujours visible, avec la
  marche à suivre par marque de téléphone dépliée d'office quand l'économie d'énergie limite l'appli.
- Carte : message clair quand l'adresse du fond de carte IGN (data.geopf.fr) est introuvable depuis
  le téléphone (connexion, « DNS privé » ou bloqueur de publicités), au lieu du message technique.

## 1.1.0 (18/12/2026, test fermé)

- Application disponible en 12 langues : français, anglais, allemand, espagnol, italien, portugais,
  néerlandais, polonais, coréen, japonais, chinois simplifié et arabe (écriture de droite à gauche,
  chiffres occidentaux). Écrans, notifications, widget, textes légaux (la version française fait foi)
  et fenêtre « Nouveautés » sont traduits ; une phrase absente d'une traduction s'affiche en anglais.
- Choix de la langue dans Explorer › Réglages : liste déroulante avec drapeaux, puis confirmation
  avant le changement (l'appli redémarre).
- Première installation : la langue du téléphone est reprise si elle est proposée, sinon anglais.
- Mise à jour depuis 1.0 : l'appli reste en français et propose une seule fois, dans la langue du
  téléphone, de passer à cette langue (ou à l'anglais si elle n'est pas proposée).
- Android 13 et plus : la langue de l'appli se règle aussi dans les paramètres système
  (« Langues des applis »).
- Les traductions ne sont chargées que pour la langue choisie : pas de ralentissement ; l'appli
  grossit d’environ 0,5 Mo.
- Fenêtre « Nouveautés » affichée une fois après chaque mise à jour.
- Comprend la relecture juridique 1.0.1 ci-dessous.

## 1.0.1 (intégrée à 1.1.0)

Relecture juridique avant publication (16/12/2026).

- Conditions d'utilisation : droit de rétractation précisé (article L221-28, 13° du Code de la
  consommation, accord recueilli par Google Play), nouvelles sections « Données publiques et
  licences » et « Droit applicable et litiges ».
- « Sources et licences » : les 10 sources réellement utilisées sont listées (Hub'Eau hydrométrie,
  nappes, température, écoulement, qualité, hydrobiologie, poissons ; Vigicrues ; VigiEau ; IGN),
  avec leur licence vérifiée. Le texte « licence à confirmer » a disparu.

## 1.0.0 (en préparation, non publiée)

Cahier des charges V1.0 du 11/12/2026 (Premium et publication Google Play).

Version Play Store finale (16/12/2026).

- Toutes les nouveautés de la version perso passent dans la version Play Store : groupes de
  favoris repliables (accueil), réglages « Apparence » (couleurs du fond d'écran, animations),
  panneau « Fond de carte et calques » sur la carte (choix du fond mémorisé). La version perso ne
  diffère plus que par le Premium débloqué.
- « Nous contacter » (Explorer et À propos) : ouvre la messagerie vers
  hydroscopedebitsrivieres@gmail.com, avec la version de l'appli et le modèle du téléphone en bas
  du message. L'écran de plantage envoie son rapport à la même adresse. Adresse ajoutée dans la
  politique de confidentialité et les conditions d'utilisation.
- Radar de pluie abandonné définitivement : supprimé du projet (écran, relais serveur, tests CI,
  documents).
- Formules (choix du 16/12/2026) : qualité de l'eau, biologie et poissons 1 an en version gratuite
  (au lieu de 3 ans) ; Premium annuel 4,99 € (au lieu de 5,99 €), mensuel inchangé à 0,99 €.
- Explorer : la liste « Modules » laisse place à « Aide et contact » (Découvrir HydroScope, Nous
  contacter, Noter HydroScope) et « Application » (Réglages, Sources, À propos).
- Présentation au premier lancement (3 écrans, choix du niveau de lecture), revue depuis Explorer.
- Demande d'avis Google Play (fenêtre officielle, au plus une fois tous les 4 mois, après 5
  ouvertures et 3 jours d'utilisation, jamais pendant une consultation).
- Fiche station : « Sur le même cours d'eau », jusqu'à 3 stations en amont et 3 en aval (ordre du
  code hydrographique Sandre), avec leur dernière mesure et l'évolution sur 24 h.
- Température de l'eau : bouton « Tout » (Premium) pour toute la chronique, téléchargée année par
  année ; résumés de chaque année. Version gratuite : la dernière année.
- Résumé du matin (Réglages, désactivé par défaut) : vers 7 h 30, une notification avec la dernière
  mesure des stations favorites et la vigilance crues en cours.
- Favoris : un seul stockage pour les stations, nappes, températures, assecs et qualité. Les favoris
  des anciennes versions sont importés automatiquement une fois (anciens fichiers conservés).

- Onglet « Analyses » des stations (mode expert, Premium ; validé par le propriétaire le 12/12/2026
  sur la version perso) : comparaison interannuelle, seuils et épisodes avec période libre sur
  calendrier, calendrier hydrologique, comparateur multistation. En version gratuite : présentation
  des outils, sans aucune valeur.
- Dossiers de favoris (accueil, onglet Débits), pour tous.
- Correction : infobulle des graphiques plus large que le graphique (plantage).

- HydroScope Premium par Google Play Billing 9.1.0 : formules mensuelle et annuelle, essai de
  7 jours seulement si Google Play le propose, prix toujours fournis par Google Play, changement de
  formule, restauration automatique et bouton « Restaurer mes achats », paiement en attente et
  abonnement suspendu sans droits, tolérance hors connexion de 7 jours. Vérification directe
  (architecture A, choisie le 11/12/2026).
- Écran « HydroScope Premium », statut d'abonnement dans Réglages, choix des favoris et alertes
  actifs après un retour à la version gratuite (rien n'est supprimé).
- Version gratuite : 5 favoris toutes catégories, 2 alertes actives, widget 1 station, historiques
  (débits et nappes 1 an, qualité, biologie et poissons 3 ans puis 1 an le 16/12/2026, ONDE 2 ans, dernière observation
  toujours visible). Premium : historiques complets, statistiques avancées, export CSV.
- Validité scientifique : « Données insuffisantes pour le calcul » sous 5 années complètes
  (module, QMNA2, moyennes mensuelles, débits classés, situation saisonnière) ou 10 années
  (QMNA5, VCN quinquennaux) ; aucune période de retour au-delà de 2 × la durée de la chronique.
- Politique de confidentialité et conditions d'utilisation (projets) lisibles dans l'application.
- Documents : BILLING, SIGNING, PLAY_CONSOLE_PROCEDURE, PLAY_DECLARATIONS, PLAY_LISTING,
  LEGAL_AND_COSTS, AUDIT_V1.

## 0.1.0 (en cours, non publiée)

Fin de la phase 2 (demande du 10/12/2026 : « passer aux phases suivantes »).

- Alertes personnelles : seuil de débit ou de hauteur sur n'importe quelle station, au-dessus (crue)
  ou au-dessous (étiage), avec repères proposés (module, QMNA5, crues calculées, crues historiques
  Vigicrues). Contrôle sur le téléphone environ toutes les 15 min, notification au franchissement
  puis au retour (marge de 2 %), et dépassement prévu si Vigicrues publie une prévision.
  Onglet « Alertes » : liste, pause, suppression, dernière mesure contrôlée.
- Partage d'un graphique en image (titre, période, source et date de consultation).

Phase 3, première partie : nappes (fiche reprise de Débits Doubs-Loue).

- Piézomètres de toute la France (Hub'Eau Piézométrie) : couche « Nappes » sur la carte, recherche
  « Nappes », section « Mes nappes » à l'accueil (étoile sur la fiche).
- Fiche piézomètre : profondeur sous le sol et niveau NGF, situation par rapport aux années passées
  (bandes colorées très bas → très haut), années superposées, chronique zoomable, statistiques
  (records, battement, IPS mensuel sur 24 mois, années les plus basses), infos et lien ADES.

Suite du cahier des charges (10/12/2026, soir).

- Widget d'écran d'accueil « Mes stations » : favoris rangés par cours d'eau (amont → aval),
  valeur, flèche de tendance et heure de mesure, puis températures suivies ; nombre de lignes
  selon la taille ; actualisé environ toutes les 30 min (WorkManager, réseau requis) et dès que
  les favoris changent ; toucher une station ouvre sa fiche.
- Restrictions d'eau en vigueur (VigiEau) : carte « Restrictions d'eau » sur les fiches station
  (eaux superficielles), nappe (eaux souterraines) et ONDE : niveau, zone d'alerte, dates de
  l'arrêté, usages restreints, lien vers l'arrêté. Constaté le 10/12/2026 : liste vide hors
  période de sécheresse (« aucune restriction en vigueur signalée »).

Retours sur test15 (11/12/2026).

- Carte : les ronds (regroupements) restent accrochés au fond quand on déplace la carte ; ils ne
  se recomposent qu'en changeant de niveau de zoom.
- Fiche qualité : trois grilles au choix, « État écologique (DCE) » (arrêté du 27 juillet 2018,
  tableau 38), « SEQ-Eau » (v2, 2003, classes par altération, comme Débits Doubs-Loue) et
  « Baignade » (directive 2006/7/CE, si la station a des analyses d'E. coli ou d'entérocoques).
  Classe de chaque analyse, tableau « Classes par année » (90e percentile, 10e pour l'oxygène),
  bandes de couleur des classes derrière les graphiques.
- Macroinvertébrés et autres indices biologiques (Hub'Eau Hydrobiologie : I2M2 avec sa classe,
  IBG, IBD, IBMR) et poissons (Hub'Eau État piscicole : note IPR et classe publiées par l'OFB) :
  dernier résultat pour tous, historique et tableau détaillés en mode expert.
- Carte « Qualité » : couches Physico-chimie, Macroinvertébrés (I2M2 depuis 3 ans) et Poissons
  (pêches depuis 4 ans), cumulables.

Bulletin « météo des rivières » (11/12/2026).

- Bouton « Météo des rivières du jour » sur l'accueil. Le bulletin résume, pour la France entière ou
  un département au choix : la vigilance crues Vigicrues (tronçons jaunes, orange, rouges), le sens
  d'évolution du débit sur 24 h de toutes les stations qui le mesurent en temps réel (environ
  1 800 : hausse rapide, hausse, stable, baisse, baisse rapide, avec les plus fortes hausses et
  baisses), et la dernière campagne d'observation des assecs (ONDE). Uniquement des mesures
  publiées : une station sans mesure récente ou sans mesure d'il y a 24 h n'est pas comptée.

Retours sur test17 (11/12/2026).

- Barre du bas : un nouvel appui sur l'onglet où l'on se trouve (Accueil, Carte, Alertes,
  Explorer) referme les fiches ouvertes et revient à l'écran principal de cet onglet. L'onglet reste
  allumé quand une fiche est ouverte par-dessus.

Retours sur test16 (11/12/2026).

- Mode sombre, vérifié dans toute l'appli : la pastille de situation des nappes (« modérément
  bas »…) dans l'en-tête avait un texte clair sur fond blanc ; corrigé. Les couleurs de la charte
  pensées pour fond blanc (violet « crue 5 ans », marine « crue 10 ans », orange des messages,
  brun/violet des années sur le graphique des nappes, record « plus haut » bleu foncé…) sont
  désormais éclaircies juste assez en mode sombre (et assombries en mode clair pour le jaune et
  l'orange) pour atteindre le contraste recommandé (4,5:1 pour un texte, 3:1 pour un trait). Les
  bandes de classes sont un peu plus marquées en mode sombre. La courbe des analyses de qualité,
  presque noire, suit maintenant la couleur du texte.
- Fiche qualité en onglets : Physico-chimie, Macroinvertébrés, Poissons, Infos (on glisse ou on
  touche l'onglet), au lieu d'une seule longue page.
- Classes de qualité pour l'IBD, l'IBMR et l'IBG (grille en note sur 20 publiée par la DRIEAT
  Île-de-France d'après l'arrêté du 25 janvier 2010 ; l'IBG a deux grilles selon la taille du cours
  d'eau, les deux classes sont affichées quand elles diffèrent), graphique de chaque indice avec ses
  bandes en mode expert. IPR : bandes du graphique selon l'arrêté du 27 juillet 2018 (tableau 34),
  la classe affichée restant celle publiée par l'OFB.

Qualité de l'eau (11/12/2026, choix du propriétaire).

- Couche « Qualité » sur la carte : les ≈ 4 370 stations (Naïades) prélevées au moins une fois
  depuis un an (référentiel gardé 7 jours sur le téléphone).
- Fiche qualité : dernières analyses de 13 paramètres (nitrates, orthophosphates, phosphore total,
  ammonium, nitrites, oxygène dissous et saturation, DBO5, carbone organique, pH, conductivité,
  matières en suspension, température) avec leur date ; historique sur 10 ans par paramètre ;
  « < valeur » quand le résultat est sous le seuil de quantification (jamais remplacé par 0) ;
  valeurs « incorrectes » du producteur écartées. Repère = limite bon/moyen de l'arrêté du
  25 janvier 2010, comparé seulement si l'unité publiée est la même ; aucun état officiel affiché.
- Étoile sur la fiche et onglet « Qualité » à l'accueil (dernier prélèvement, nitrates, nombre de
  paramètres hors repère).

Carte enrichie (10/12/2026, soir, choix du propriétaire).

- « Vigilance crues » : les 337 tronçons Vigicrues tracés et colorés selon la vigilance
  officielle publiée (vert, jaune, orange, rouge ; jamais déduite d'un débit), légende avec le
  nombre de tronçons par couleur et l'heure de récupération ; toucher un tronçon affiche son nom
  et la signification du niveau. Format constaté en CI : MultiLineString WGS84.
- « Cours d'eau » : couche « Hydrographie » de l'IGN (Géoplateforme, PM_6_18) par-dessus le fond.

Retours sur test12 (10/12/2026, soir).

- Radar retiré de l'application (onglet supprimé ; relais serveur conservé hors de l'appli).
- Accueil en onglets, comme Débits Doubs-Loue : Débits (vigilance, mes stations, widget),
  Nappes, Températures, Assecs ; on passe de l'un à l'autre en glissant le doigt.
- Carte : au retour d'une fiche, la carte est au même endroit et au même zoom.

Retours sur test11 (10/12/2026, soir).

- Carte : les points Nappes, Température et Assecs se touchent de nouveau (le toucher utilisait
  encore les points de la couche Rivières affichée au départ).
- Widget : « Choisir les stations du widget » (accueil) : cocher les stations et les ranger avec
  des flèches ; les premières sont celles affichées. « Ordre automatique » rétablit le rangement
  par cours d'eau. Indique le nombre de lignes visibles à la taille actuelle du widget.

Retours sur test10 (10/12/2026, soir).

- Radar mis de côté à la demande du propriétaire (écran et relais conservés, inactifs).
- Widget : carte « Widget d'écran d'accueil » à l'accueil avec un bouton « Ajouter le widget »
  (ajout direct si le lanceur le permet, sinon marche à suivre) ; aperçu dans la liste des widgets.
- Alertes appli fermée : carte de diagnostic dans l'onglet Alertes (optimisation de batterie,
  restriction en arrière-plan, mise en veille Android, liste des derniers contrôles « appli
  ouverte / appli fermée »), boutons vers les réglages Android et aide par marque.

Retours sur test8 (10/12/2026).

- Couche « Assecs » : corrigée sur téléphone. L'API Écoulement renvoie l'adresse de la page
  suivante en « http », refusée par Android ; toutes les pages Hub'Eau passent en « https ».
- Onglets des fiches station et nappe : on peut glisser le doigt pour changer d'onglet
  (sur un graphique, le glissement reste la lecture des valeurs).
- Favoris (étoile) sur les fiches température et ONDE ; section « Températures et assecs » à l'accueil.
- « Mes stations » rangées par cours d'eau, de l'amont vers l'aval (ordre du code hydrographique).

Corrections du 10/12/2026 (retours sur test6).

- Partage d'un graphique : plantage sur téléphone corrigé (image « matérielle » copiée avant dessin).
- Carte « Température » : seules les stations en service sont affichées (mesures publiées depuis un an).
- ONDE et Température ont chacun leur propre accès réseau : la panne de l'un ne bloque plus l'autre.
  Les messages d'indisponibilité donnent la cause (erreur du service, délai dépassé, réseau…).
- Fiche température : valeurs impossibles (hors 0 à 35 °C) et journées douteuses (sonde hors de
  l'eau) écartées des résumés, avec un avertissement « mesures brutes non validées ».

Phase 3, suite : température de l'eau et assecs.

- Couche « Température » sur la carte (stations Hub'Eau Température des cours d'eau) et fiche :
  dernière mesure publiée avec sa date (et son retard s'il dépasse 3 jours), courbe 30 jours
  ou un an (moyennes journalières), repères 20 et 25 °C, résumé par année, image partageable.
- Couche « Assecs » sur la carte : dernière observation ONDE (OFB) de chaque site sur 400 jours,
  en couleurs (visible, faible, non visible, assec), et fiche avec les observations de l'année
  et le décompte des années précédentes.

Identité et fiche station de Débits Doubs-Loue (demande du 10/12/2026).

- Couleurs, formes, typographie Raleway et en-têtes ondulés identiques à Débits Doubs-Loue.
- Fiche station : en-tête ondulé avec débit, hauteur, tendance et état hydrologique.
  - Mode expert : onglets Direct, Historique, Statistiques, Infos comme Débits Doubs-Loue
    (graphique zoomable avec lignes de référence et prévision officielle, 7 grandeurs élaborées
    avec dates et export CSV, module, QMNA5, VCN, crues 2 à 50 ans, débits mensuels et classés).
  - Mode grand public : « En ce moment » en phrases, graphique en dégradé avec lecture au doigt,
    trois chiffres clés, débit moyen de chaque mois, crues, la station.
- Accueil : en-tête ondulé, cartes de stations avec grand chiffre et courbe des 48 dernières heures.
- Carte nationale : toutes les stations géolocalisées sur fond IGN (plan, plan gris, photo),
  regroupées selon le zoom ; toucher une station ouvre sa fiche.

Socle de l'application.

- Référentiel national des stations Hub'Eau (≈ 6 570 stations constatées le 10/12/2026), stocké sur
  l'appareil et mis à jour chaque semaine.
- Recherche par rivière, station, commune, département ou code, sans tenir compte des accents.
- Fiche station : débit et hauteur actuels, fraîcheur de la mesure, tendance (1 h à 7 jours),
  graphique 6 h à 30 jours, historique des débits journaliers, informations techniques et sources.
- Situation saisonnière du débit (percentile sur ±15 jours, au moins 10 années de référence).
- Vigilance crues nationale à l'accueil, crues historiques et prévisions officielles Vigicrues sur la fiche.
- Favoris, mode grand public / expert, thème clair / sombre / système.
- Débits journaliers : la valeur du site est retenue quand Hub'Eau renvoie aussi celles de ses stations.
