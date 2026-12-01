# Privacy

Lean Home has no account, no analytics, no ads and no server of its own. The home screen never goes online. Background
jobs in the app contact these services. Turn the weather off in Lean Home's settings and the first two are never
contacted; its saved location is deleted too.

| Service | What for | What it gets | When |
| --- | --- | --- | --- |
| ipapi.co (weather on) | your approximate city, for the weather | your public IP address | about once a day |
| Open-Meteo (weather on) | the weather | that approximate location and your IP address | at most every 30 minutes |
| TMDB (api.themoviedb.org, image.tmdb.org) | artwork | your TMDB key, country setting, titles and your IP address | about every 6 hours, only with a key |
| Netflix (netflix.com/tudum) | the weekly Top 10 | your IP address | when a new week is due, only with a key and *All ages* |

The TMDB key you type, the location, weather, artwork, app order and recent apps stay on the TV, in the app's private storage, and go with it
when you uninstall.

Permissions, and why:

- **USB debugging** (ADB on the TV itself): switches the home screen, turns apps off and on, and lists APK files for
  Add apps.
- **Accessibility service**: sees remote buttons so it can open the right app. It doesn't read the screen. Only on in
  Lean Home mode.
- **Usage access**: puts recent apps first. Original takes it back.
- **Install and delete packages**: Add apps and Uninstall. Android's own screen asks you each time.
- **Start after boot**: checks that the mode you chose is still on.
