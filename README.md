# HTML → APK

Nahraj HTML, GitHub ti z neho automaticky zostaví Android aplikáciu (.apk).

## Jednorazové nastavenie
1. Na GitHube vytvor nový repozitár (napr. `html2apk`, môže byť **Private**).
2. Nahraj doň **celý obsah** tohto ZIPu (Add file → Upload files) – vrátane skrytého priečinka `.github`.
   - Na mobile je najjednoduchšie rozbaliť ZIP a nahrať súbory cez prehliadač v režime „Verzia pre počítač“.
3. V repozitári: **Settings → Actions → General → Workflow permissions → Read and write** → Save.

## Ako spraviť APK
1. Otvor priečinok `www` → **Add file → Upload files** → nahraj svoje `.html` (môžeš aj obrázky, CSS, JS).
   - Hlavný súbor by sa mal volať `index.html`. Ak nie, použije sa prvý `.html` súbor.
   - Voliteľne pridaj `icon.png` (štvorcový, napr. 512×512) = ikona appky.
2. V súbore `app.properties` nastav názov appky a `appId` (pre každú inú appku iné ID, inak sa prepíšu).
3. Commit → na karte **Actions** beží „Build APK“ (~3–5 min).
4. Hotové APK nájdeš v **Releases** (vpravo na hlavnej stránke repa) → klikni na `.apk` → nainštaluj.

Ručné spustenie: Actions → Build APK → Run workflow.

## Čo appka vie
- Funguje offline (HTML je zabalené v APK), localStorage funguje.
- `<input type="file">` – výber súborov z telefónu.
- Sťahovanie súborov cez `<a download>` (blob/data) sa uloží do **Stiahnuté**.
- Odkazy http(s) sa otvárajú v prehliadači, tlačidlo Späť ide späť v histórii.
- Každý build má vyššie číslo verzie a rovnaký podpis → nová verzia sa nainštaluje cez starú.

> Podpisový kľúč `app/release.jks` je súčasťou repa (heslo `html2apk`). Na súkromné appky to stačí;
> na Google Play by si potreboval vlastný, tajný kľúč.
