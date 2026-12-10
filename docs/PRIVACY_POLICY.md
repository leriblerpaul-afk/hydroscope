# Politique de confidentialité (projet)

Document de travail, à relire avant publication. Version applicable à HydroScope 0.1.0.

## Ce que l'application ne fait pas

- Pas de compte utilisateur, pas d'inscription.
- Pas de publicité, pas de traceur publicitaire, pas de mesure d'audience.
- Pas d'accès à la position (aucune permission de localisation demandée).
- Pas d'envoi de vos favoris ou réglages à un serveur.

## Ce qui reste sur votre appareil

Favoris, alertes personnelles (stations et seuils choisis), réglages (mode de lecture, thème), référentiel des stations et mesures en cache.
Ces données sont supprimées en désinstallant l'application ou en effaçant ses données.
La sauvegarde Android de l'utilisateur (si elle est activée sur le téléphone) inclut les réglages
et la base locale, pour retrouver ses favoris sur un nouvel appareil. Point technique à traiter :
la base contient aussi les mesures en cache ; au-delà de 25 Mo, Android ignore la sauvegarde.
Les favoris devront être isolés dans un stockage séparé.

## Connexions réseau

L'application interroge directement des services publics : Hub'Eau (`hubeau.eaufrance.fr`) et
Vigicrues (`www.vigicrues.gouv.fr`). Comme pour tout site web, ces services reçoivent votre adresse IP
et l'identifiant d'application envoyé dans l'en-tête User-Agent (« HydroScope » et sa version).

La carte nationale télécharge les fonds de carte de la Géoplateforme de l'IGN (`data.geopf.fr`) :
ce service reçoit votre adresse IP et les numéros des tuiles affichées, donc la zone que vous
regardez sur la carte. Votre position GPS n'est jamais utilisée (aucune permission de localisation).

## Permissions Android

`INTERNET`, `ACCESS_NETWORK_STATE` et `POST_NOTIFICATIONS`. Cette dernière n'est demandée qu'au
moment où vous créez une alerte : les alertes sont calculées sur le téléphone (aucun serveur ne
connaît vos stations ni vos seuils) ; le téléphone interroge Hub'Eau, et Vigicrues pour les
prévisions, environ toutes les 15 minutes tant qu'au moins une alerte est active.

## Évolutions prévues

Si une fonction future demande la position (stations proches), un compte ou un serveur
(alertes à distance, Premium), cette politique sera mise à jour avant la publication de la fonction.
