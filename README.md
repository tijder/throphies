# throphies

CLI om trophies/achievements van een gebruiker te downloaden en te exporteren naar
één gemeenschappelijk JSON-formaat, identiek over alle platforms.

## Status

| Platform | Status | Auth |
|---|---|---|
| PSN | ✅ werkend | `--npsso` (of env `PSN_NPSSO`) |
| Steam | ✅ werkend | keyless `--cookie` (env `STEAM_COOKIE`), of `--api-key` + `--steamid` |
| Ubisoft | ⏳ gepland | `--username` + `--password` (onofficiële API) |
| GOG | ⏳ gepland | `--token` / `--login-code` |

Secrets kunnen als CLI-argument worden meegegeven of, als ze worden weggelaten,
via een environment variable — zo belanden ze niet in je shell-history.

## Bouwen

JVM jar:

```bash
./gradlew bootJar
# -> build/libs/throphies-<versie>.jar
```

GraalVM native image (vereist een GraalVM JDK 25 met `native-image`):

```bash
# Wijs JAVA_HOME naar GraalVM; Gradle's toolchain pakt 'm dan voor nativeCompile.
JAVA_HOME=~/.jdks/graalvm-ce-25.0.2 ./gradlew nativeCompile
# -> build/native/nativeCompile/throphies   (standalone binary, ~0,02s opstarttijd)
```

## Gebruik

Hieronder met de native binary; vervang `./build/native/nativeCompile/throphies`
door `java -jar build/libs/throphies-*.jar` om de JVM-variant te gebruiken.

```bash
# Overzicht van commando's
./build/native/nativeCompile/throphies help

# PSN — npsso ophalen: zie "PSN: npsso-token ophalen" hieronder
./build/native/nativeCompile/throphies psn --npsso <token> --out psn.json
PSN_NPSSO=<token> ./build/native/nativeCompile/throphies psn --out psn.json

# Steam — keyless: zie "Steam: cookie ophalen" hieronder (werkt op privé profiel)
STEAM_COOKIE=<steamLoginSecure> ./build/native/nativeCompile/throphies steam --out steam.json

# Steam — alternatief met API key via https://steamcommunity.com/dev/apikey
./build/native/nativeCompile/throphies steam --api-key <key> --steamid <id|vanity> --out steam.json

# Alles ophalen én samenvoegen: elke provider met credentials wordt opgehaald en
# dezelfde game wordt over platforms gegroepeerd in één document.
PSN_NPSSO=<token> STEAM_COOKIE=<steamLoginSecure> \
  ./build/native/nativeCompile/throphies all --out all.json
```

Zonder `--out` wordt de JSON naar stdout geprint.

## Cross-provider samenvoegen (`all`)

Het `all`-commando haalt elke provider op waarvoor je credentials hebt (PSN via
`--npsso`; Steam via `--steam-cookie`, of `--steam-api-key` + `--steamid`) en schrijft
één **merged** document. Dezelfde game over platforms wordt gegroepeerd op een
genormaliseerde titel (trademark-symbolen, edition-suffixes en Romeinse cijfers
worden genormaliseerd, zodat `Red Dead Redemption II` en `Red Dead Redemption 2`
matchen). Ontbrekende credentials → die provider wordt overgeslagen met een melding.

Groeperen gebeurt op **game-niveau**; de trophy-lijsten blijven per platform apart
(de sets verschillen). `sources` is een lijst, dus een game kan **meerdere sources
van hetzelfde platform** bevatten — bijvoorbeeld een PS3- én PS4-uitgave, of
`Sleeping Dogs` naast `Sleeping Dogs: Definitive Edition` op Steam.

Elke source krijgt waar mogelijk **artwork** (`images`: `cover`, `background`,
`logo`, `header`). Voor Steam worden die keyless uit de app-id afgeleid (publieke
Steam-CDN). Niet elke (oudere/indie) game heeft alle varianten, dus elke URL wordt
met een HEAD-request **geverifieerd** en alleen geldige worden opgenomen — geen
kapotte links. De PSN-trophy-API levert geen cover/background-art, dus PSN-sources
hebben alleen hun trophy-`iconUrl` en `images: null`. (Covers voor PSN-only games
zouden een externe bron als SteamGridDB/IGDB vereisen — nog niet ingebouwd.)

> **Efficiënt herhalen**: bestaat het `--out`-bestand al, dan worden de daarin al
> geverifieerde images hergebruikt en niet opnieuw gecheckt; alleen nieuwe games
> worden online geverifieerd. Dat scheelt honderden HEAD-requests per run.

### Images lokaal downloaden

Met `--download-images <dir>` worden alle afbeeldingen lokaal gespiegeld: de
game-art én de **trophy-icons**. Bestaande, niet-lege bestanden worden
overgeslagen, dus een herhaalde run haalt alleen nieuwe op.

```bash
./build/native/nativeCompile/throphies all --out all.json --download-images images
```

Mapstructuur:

```
images/<platform>/<gameId>/            game-art (cover/background/logo/header of icon)
images/<platform>/<gameId>/trophies/   één bestand per trophy-icon
```

Bijvoorbeeld `images/steam/8930/library_600x900.jpg` (cover) en
`images/steam/8930/trophies/<hash>.jpg`. Voor een volledige bibliotheek is dit al
gauw enkele honderden MB's (in dit project ~14.700 bestanden, ~440 MB), dus de map
staat in `.gitignore`.

```json
{
  "exportedAt": "2026-06-29T…",
  "games": [
    {
      "title": { "en": "Red Dead Redemption 2" },
      "matchKey": "red dead redemption 2",
      "sources": [
        { "platform": "psn",   "id": "NPWR09412_00", "earned": 12, "total": 51, "trophies": [ … ] },
        { "platform": "steam", "id": "1174180", "earned": 30, "total": 51,
          "images": {
            "cover":      "https://cdn.cloudflare.steamstatic.com/steam/apps/1174180/library_600x900.jpg",
            "background": "https://cdn.cloudflare.steamstatic.com/steam/apps/1174180/library_hero.jpg",
            "logo":       "https://cdn.cloudflare.steamstatic.com/steam/apps/1174180/logo.png",
            "header":     "https://cdn.cloudflare.steamstatic.com/steam/apps/1174180/header.jpg"
          },
          "trophies": [ … ] }
      ]
    }
  ]
}
```

### Overrides voor uitzonderingen

Wat de normalisatie verkeerd groepeert (of juist niet), corrigeer je met een
alias-bestand: een JSON-map van `"platform:gameId"` naar een geforceerde match-key.

```bash
./build/native/nativeCompile/throphies all --aliases aliases.json --out all.json
```

```json
{
  "psn:NPWR09412_00": "red dead redemption 2",
  "steam:1174180":    "red dead redemption 2",
  "steam:307690":     "sleeping dogs original"
}
```

> Bewuste keuze: cosmetische edities (Definitive/GOTY/Remastered) worden samengevoegd,
> maar het woord *Remake* blijft staan zodat een remake niet met het origineel valt.
> Wil je een remaster tóch los? Geef die source een eigen match-key in het alias-bestand.

## Meerdere talen

Met `--langs en,nl,de` haal je trophy-namen en -omschrijvingen in meerdere talen
tegelijk op. Ze worden per trophy opgeslagen als een `{ taalcode: tekst }`-object;
de **eerste** taal is canoniek en bepaalt match-keys, titels en sortering. Zonder
`--langs` (of env `THROPHIES_LANGS`) is de standaard `en`.

```bash
PSN_NPSSO=<token> STEAM_COOKIE=<cookie> \
  ./build/native/nativeCompile/throphies all --langs en,nl --out all.json
```

Wat taalonafhankelijk is (type, rarity, unlock-status en -datum, icoon) wordt één
keer opgehaald; alleen de namen/omschrijvingen worden per taal opgehaald. **Game-
titels** worden alleen in de canonieke taal opgehaald (trophy-teksten dus wél in
alle talen). Steam-taalcodes worden automatisch vertaald (`nl` → `dutch`, enz.);
een onbekende code wordt ongewijzigd doorgegeven.

> **Incrementeel her-ophalen.** Bestaat het `--out`-bestand al, dan worden de talen
> die er al in staan **niet** opnieuw opgehaald — alleen ontbrekende talen (en
> nieuwe games/trophies) gaan over het netwerk. De unlock-status wordt wél elke run
> ververst, zodat nieuwe trophies verschijnen. Voorbeeld: staat `all.json` al vol in
> `en` en draai je later met `--langs en,nl`, dan wordt alleen `nl` opgehaald.
> Forceer een volledige her-ophaling met `--refresh true`.

## PSN: npsso-token ophalen

Het `npsso`-token is een sessiecookie van je PlayStation-account. Je krijgt het
**alleen** terug als je in dezelfde browser al bent ingelogd — daar gaat het
meestal mis.

Stap voor stap:

1. Open een normale browser (geen incognito, en zet eventuele ad-/script-blockers
   uit voor `sony.com`).
2. Ga naar **https://www.playstation.com** en log **eerst** in (knop *Sign In*
   rechtsboven) met je PSN-account. Rond een eventuele 2FA helemaal af.
3. Ga daarna — in **hetzelfde** browservenster, in een nieuw tabblad — naar:

   ```
   https://ca.account.sony.com/api/v1/ssocookie
   ```

4. Je ziet nu platte JSON, bijvoorbeeld:

   ```json
   {"npsso":"AbCd...64-tekens...XyZ"}
   ```

   Kopieer **alleen de waarde** tussen de aanhalingstekens (zonder `"`). Dat is je
   `--npsso`-token.

### Veelvoorkomende fouten

| Wat je ziet | Oorzaak / oplossing |
|---|---|
| `{"npsso":null}` of een redirect naar een loginpagina | Je bent niet (meer) ingelogd. Log eerst in op stap 2 en ververs daarna de `ssocookie`-URL. |
| "Access Denied" / een Cloudflare- of foutpagina | Gebruik de exacte URL in een gewone browser, niet in incognito met blockers. Ververs de pagina ná het inloggen. |
| `Error: Check npsso` bij het draaien van de tool | Het token is ongeldig of verlopen. npsso's verlopen na ~2 maanden — herhaal de stappen voor een vers token. |
| Je belandt op de `oauth/authorize`-pagina met een fout | Gebruik **niet** die URL. Alleen `…/api/v1/ssocookie` geeft het npsso terug. |

> Tip: het token is gevoelig (geeft toegang tot je account). Geef het bij voorkeur
> mee via de env-var `PSN_NPSSO` in plaats van als argument, en deel het niet.

## Steam: keyless via cookie

De keyless modus gebruikt je `steamLoginSecure`-sessiecookie i.p.v. een Web API-key,
en werkt op een **privé** profiel (je haalt je eigen data op). Onder water:

- de game-lijst komt van de officiële Web API, geauthenticeerd met het access-token
  dat in de cookie zit (geen developer-key nodig);
- per **gespeelde** game worden de achievements uit de server-rendered community-
  pagina gehaald — exact wat je in de browser ziet (naam, omschrijving, icoon,
  unlock-status en -datum).

Je cookie ophalen:

1. Log in op **https://steamcommunity.com**.
2. DevTools (F12) → **Application/Storage** → **Cookies** → `https://steamcommunity.com`.
3. Kopieer de waarde van **`steamLoginSecure`** (vorm: `7656…%7C%7CeyA…`). Je steamID
   zit erin, dus `--steamid` is niet nodig.

```bash
STEAM_COOKIE='7656...%7C%7CeyA...' ./build/native/nativeCompile/throphies steam --out steam.json
```

> Alleen gespeelde games worden opgehaald (ongespeelde hebben niets ontgrendeld).
> De cookie is gevoelig en verloopt na verloop van tijd — haal 'm opnieuw op als de
> tool een 401/leeg resultaat geeft. Global rarity-percentages worden in deze modus
> niet meegenomen (wel in de API-key modus). Let op: de `earnedAt` uit de community-
> pagina is **zoneloos** (zonder `Z`/offset) — Steam toont die tijd in je
> accounttijdzone, die de pagina niet prijsgeeft. De API-key-modus en PSN leveren
> wél UTC-instants.

## JSON-formaat

```json
{
  "platform": "psn",
  "user": { "id": "me" },
  "exportedAt": "2026-06-29T12:00:00Z",
  "languages": ["en", "nl"],
  "games": [
    {
      "id": "NPWR12345_00",
      "name": { "en": "God of War" },
      "platform": "PS4",
      "progress": 87,
      "trophies": [
        {
          "id": "1",
          "name": { "en": "The Journey Begins", "nl": "De reis begint" },
          "description": { "en": "...", "nl": "..." },
          "type": "bronze",
          "rarity": 42.3,
          "earned": true,
          "earnedAt": "2024-01-02T18:33:00Z"
        }
      ]
    }
  ]
}
```

`type` is `bronze`/`silver`/`gold`/`platinum` voor PSN en `achievement` voor Steam.
Lege/onbekende velden worden weggelaten uit de output. `name` en `description` zijn
**altijd** een `{ taalcode: tekst }`-object (ook bij één taal); zie *Meerdere talen*.
