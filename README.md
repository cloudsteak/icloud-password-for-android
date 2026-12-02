# iCloud Jelszavak

Androidos széf a saját iCloud-jelszavakhoz. A felület magyar. A jelszavak a készüléken maradnak, az Android kulcstárával titkosítva. Nincs saját szerver.

Az alkalmazás a hivatalos Apple-bejelentkezést indítaná (`appleid.apple.com`), majd a rendszer automatikus kitöltő szolgáltatásaként adná tovább a jelszavakat más alkalmazásoknak és böngészőknek. Az Apple nem ad ehhez nyilvános Android-API-t. A zárt iCloud Keychain protokoll nincs megvalósítva. A részletes terv a projekt dokumentációjában van.

## Követelmények

- minSdk 33 (Android 13), targetSdk 37, compileSdk 37.2 (a közzétett stabil platform)
- JDK 17
- Android SDK Platform 37.2 és Build-Tools 37

## Fordítás

```bash
export ANDROID_HOME="$HOME/android-sdk"
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Ha az Apple fejlesztői fiókodban van Services ID és https visszatérési cím, a `local.properties` fájlba teheted. Ezek nélkül a bejelentkezés nem nyit böngészőt, és a jelszavak akkor sem tölthetők le, ha a bejelentkezés később sikerül.

```
APPLE_SERVICES_ID=
APPLE_REDIRECT_URI=
```

A visszatérés egyedi sémája, ha egy saját szerver ide irányít: `icloudjelszavak://apple-callback`.
