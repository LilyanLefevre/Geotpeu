# Geotpeu

Widget Android qui affiche l'état de charge d'une Peugeot e-208 via l'API Stellantis Connected Car v4.

## Archi

```
domain/   ChargeState, ChargingStatus, VehicleRepository   ← aucune dépendance Android
data/     StellantisAuth (OAuth2 + PKCE), ConnectedCarApi, SessionStore (chiffré Keystore), mapper
widget/   ChargeWidget (Glance), RefreshWorker (WorkManager, 15 min)
ui/       MainActivity : login + état courant
```

Le widget ne connaît que `ChargeState`. Pour passer par un relais maison un jour, il suffit d'une autre implémentation de `VehicleRepository`.

## Premier lancement

1. Installe l'APK (onglet **Actions** du dépôt → dernier build → artifact `geotpeu-debug-apk`).
2. Dans l'appli, **Récupérer depuis MyPeugeot** lit `client_id` / `client_secret` dans l'appli MyPeugeot installée (fichier `res/raw-<langue>-r<PAYS>/parameters.json` de l'APK, comme psa_car_controller). Sinon, saisis-les à la main. Ils sont stockés chiffrés (Android Keystore) et jamais dans le code.
3. **Ouvrir la page de connexion** → login MyPeugeot.
4. La redirection `mymap://oauth2redirect/fr?code=…` revient dans l'appli. Si l'appli MyPeugeot est installée, Android peut te demander laquelle ouvrir : choisis Geotpeu.
   Si rien ne revient, récupère `code=` dans l'URL (outils dev du navigateur) et colle-le dans le champ prévu.
5. Ajoute le widget sur l'écran d'accueil. Un tap dessus relance une actualisation.

## Build local

```
./gradlew assembleDebug testDebugUnitTest   # JDK 17, local.properties avec sdk.dir
./gradlew installDebug                       # sur le téléphone branché (adb)
```

Une APK de la CI et une build locale n'ont pas la même clé de debug : passer de l'une à l'autre impose de désinstaller.

## Notes

- Endpoints : IDP `idpcvs.peugeot.com/am/oauth2/{authorize,access_token}`, API `api.groupe-psa.com/connectedcar/v4/user/vehicles/{id}/status` avec `client_id` en query et le header `x-introspect-realm: clientsB2CPeugeot`. Repris de [psa_car_controller](https://github.com/flobz/psa_car_controller).
- Le schéma de redirection est dans `app/build.gradle.kts` (`redirectScheme`). Si ton appli dev a sa propre redirect URI, change-le là et dans `Brand`.
- La donnée affichée a l'âge de la dernière remontée de la voiture (`updatedAt`), pas de l'appel API.
