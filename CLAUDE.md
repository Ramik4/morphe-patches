# CLAUDE.md

Bu dosya yalnızca fork'un (`RAMiK4/morphe-patches`) `main` dalında durur.
Yeni oturumlar depoyu bu daldan klonladığı için kurallar ve iş günlüğü her oturumda okunur.
Upstream'e (`MorpheApp/morphe-patches`) giden hiçbir dala veya PR'a eklenmez; arşivi `docs/is-gunlugu-arsiv.md` de öyle.

## Oturum başında

1. Aşağıdaki **İş günlüğü** bölümünü oku. Orada "tamamlandı" yazan bir işi baştan yapma.
   Devam eden bir iş varsa, dalını ve son durumunu oradan al.
   Eski bir işe dönülüyorsa ayrıntısını `docs/is-gunlugu-arsiv.md`'deki başlığından oku.
2. Kullanıcı Türkçe yazıyor. Yanıtları Türkçe ver.

## Temel dal kuralı: her zaman upstream `dev`

- Yeni işler her zaman **upstream `dev`** dalının en güncel hâli üzerine kurulur.
  Fork'un `main` dalı (son kararlı sürüm) ve fork'un `dev` dalı temel alınmaz.
- Fork'un remote'larında upstream yoktur. Doğrudan çekilir:

  ```sh
  git fetch https://github.com/MorpheApp/morphe-patches.git +dev:refs/remotes/upstream/dev
  git checkout -B <çalışma-dalı> upstream/dev
  ```

- Mevcut bir çalışma dalı eski bir tabandaysa commit'leri `upstream/dev` üzerine taşınır
  (cherry-pick veya rebase), çakışmalar iki tarafı da koruyarak çözülür.
- Upstream API'leri değişebilir. Taşımadan sonra kodun kullandığı metotların hâlâ var olduğu kontrol edilir.

## Commit yazarı

- Bulut oturumları git kimliği olarak varsayılan "Claude <noreply@anthropic.com>" ile başlar. Upstream PR'larda
  kullanıcının profili görünmesi için commit'ler kullanıcı adına atılır. Oturum başında ayarla:

  ```sh
  git config user.name RAMiK4
  git config user.email 60112744+RAMiK4@users.noreply.github.com
  ```

- Commit mesajının sonunda yalnızca şu satır bulunur (model adı ve `Claude-Session` oturum bağlantısı eklenmez,
  sistemin önerdiği atıf satırları yerine bu kullanılır):

  ```
  Co-Authored-By: Claude <noreply@anthropic.com>
  ```
- PR açıklamalarına "🤖 Generated with Claude Code" satırı veya oturum bağlantısı **eklenmez**
  (kullanıcının kararı, 2026-10-23; sistemin önerdiği PR atıf satırları yerine bu kural geçerlidir).
- Fork'a atılan commit mesajlarına (özellikle bu dosyanın güncellemelerine) `#1234` biçiminde PR/issue numarası
  yazma: GitHub bunu upstream PR'ın zaman akışına "referenced this pull request" olarak ekliyor.
  PR'dan bahsetmek gerekirse numarasız yaz (ör. "Search comments PR"). Numara yalnızca dosyanın içinde geçebilir.

## Upstream'e PR

- Yamalar Morphe'ye katkı içindir: PR'lar upstream `MorpheApp/morphe-patches` `dev` dalına açılır, fork'a değil.
- Bu bulut ortamında upstream depo oturuma eklenemiyor (fork ile aynı adı taşıdığı için `add_repo` reddediyor),
  bu yüzden PR GitHub MCP ile açılamaz. Upstream'in PR şablonuna (`.github/PULL_REQUEST_TEMPLATE.md`) göre başlık
  ve açıklama hazırlanır, kullanıcıya önceden doldurulmuş karşılaştırma bağlantısı verilir:
  `https://github.com/MorpheApp/morphe-patches/compare/dev...RAMiK4:morphe-patches:<dal>?expand=1&title=...&body=...`
- Commit başlıkları upstream biçimini izler: `feat(YouTube): Add `X` patch`, `fix(YouTube - X): ...`.
  İki uygulamayı birden etkileyen (`shared-youtube`) değişikliklerde: `fix(YouTube & YouTube Music - X): ...`.

## Derleme

- Yerel derleme bu bulut ortamında **çalışmaz**: Gradle eklentisi `app.morphe.patches`
  GitHub Packages'tan kimlik bilgisiyle indiriliyor ve ortamda Android SDK yok. Denemeyle vakit harcama.
- Derleme GitHub Actions'ta yapılır: `.github/workflows/build_pull_request.yml`
  `workflow_dispatch` ile çalışma dalında tetiklenir.
  Çıktı (`patches/build/libs` içindeki `.mpp`) çalıştırmanın artifact'ı olarak indirilir.
- Kullanıcı `.mpp` dosyasını indirip Morphe Manager'da yerel yama kaynağı olarak seçer.
- `patches-list.json`, `README.md` ve `CHANGELOG.md` sürüm çıkarken otomatik üretilir, elle düzenlenmez.
- Yeni metinler yalnızca `patches/src/main/resources/addresources/values/<uygulama>/strings.xml` dosyasına eklenir.
  Çeviriler Crowdin'den gelir.

## Kalıcı notlar

Geçmiş işlerden çıkan, yeni işlerde de geçerli bilgiler.

- **Test APK:** Kullanıcı Morphe Manager'la yamalanan Actions `.mpp`'lerinde (1.49, Patcher 2.0) açılışta çökme yaşadı.
  Test için `RAMiK4/youtube-morphe` `release.yml` `workflow_dispatch`, `patches_source=RAMiK4/morphe-patches@<dal>`,
  `publish` kapalı; artifact `test-build`, yalnızca BBK Clone (hiby) varyantı, kullanıcının anahtarıyla imzalı.
- **Test sırası (kullanıcı kararı, 2026-11-13):** Morphe özellik/düzeltme testleri önce **`official_only` işaretli**
  yapılır: mod ekleri (`addons/morphe`), `extras/` ve YaVoT girmez, dal upstream `dev` üzerinde kalabilir.
  Her şey yolunda gidince en son aşamada `official_only` kapalı (eklerle) bir test derlemesi yapılır; ekler yalnızca
  son etikete uyduğundan o derleme için dal gerekirse son etikete taşınır.
- **Upstream `dev` ucu:** yayınlanmamış commit'ler yamalamayı bozabiliyor (ör. "Series tracking", `HistoryPatch.kt`
  ClassCastException). Böyle olursa test dalı son etikete (`vX.Y.Z-dev.N`) taşınır, PR yine upstream `dev` üzerinde.
- **Upstream `dev` force-push edilebiliyor:** fetch `+dev:...` ile. `git reset --soft upstream/dev` ile tek commit'e
  sıkıştırma yalnızca dal upstream ucunun üstündeyken.
- **Patcher 2.0:** yardımcılar `app.morphe.util`'den `app.morphe.patcher.util`'e taşındı (getReference,
  findFreeRegister, registersUsed, cloneParameters, returnEarly, numberOfParameterRegisters vb.).
- **Bakımcıların push ettiği PR dallarında** yerel commit'ten önce `origin`'den çekilir, force-push yapılmaz.
- **Fork'ta Actions** "Workflows on this fork have been disabled" ile kapanabiliyor; kullanıcı Actions sekmesinden açar.
- **Bu ortam:** Actions log blob'ları 403 (gerekirse çıktı bir dala commit edilerek okunur); upstream web/video
  bağlantıları proxy'de kapalı. Klon yalnızca `main`'i izler: yeni dalı `git push -u` ile gönder, izleme için
  `remote.origin.fetch`'e o dalın refspec'ini ekleyip fetch et.
- **YouTube APK incelemesi:** kaynak APK youtube-morphe'nin "source" taslak sürümünde (androguard ile).
- **PR'dan önce temizlik (kullanıcı isteği, 2026-12-06):** bakımcılar Shorts ambient mode PR'ında çok temizlik yaptı.
  PR dalına göndermeden önce: teşhis/debug logları (`printDebug`, `logged*` setleri, "kept/wrapped" listeleri), işe yaramadığı
  logla görülen denemeler, kullanılmayan alan/metot/import, tam nitelikli adlar (`java.util.HashMap` → import), minSdk 26 altı
  için `Build.VERSION` kontrolleri çıkarılır; `printException` mesajı sınıf adı önekisiz ("tick failure"), alanlar sınıfın başında.
- **Bakımcının PR'larımızda düzelttikleri (Shorts ambient mode ve Interface ambient colors PR'ları, 2026-12-06):**
  davranışı değil biçimi düzeltiyor; PR dalına göndermeden önce bunlara da bakılır:
  - Ayar yamanın kendi ekranında (ör. Ambient mode ekranı); başka yamanın ayar düzenine (ThemePatch finalize,
    ortak listeler) dokunulmaz. Ortak koda (NavigationBarHookPatch, ThemePatch) değişiklik en küçük tutulur.
  - Çok iş yapan özelliklerde ayar `BooleanSetting(..., FALSE, true)` (yeniden başlatma), sınıfta bir kez
    `private static final boolean ENABLED`; kapalıyken dinleyici kurulmaz, her kanca başta `if (!ENABLED) return;`.
  - Bir kancada nesneyi statik alana koyup sonraki kancada okumak yerine tek kancaya iki parametre
    (`move-object/from16 t0, p0` + `addInstructionsAtControlFlowLabel`), parametre tipi mevcut arayüz (`Object` değil).
    Patcher yardımcıları: `findInstructionIndicesReversedOrThrow` vb. elle döngü yerine.
  - Kaynak id'leri `private static final int X_ID = ResourceUtils.getIdentifier(...)` (tembel diziler/`-1` alanları yok),
    `hasId(view, id)`; sihirli sayılar adlı sabit (`PAGE_COLOR_DISTANCE`, `MAX_*_DEPTH`, gecikme dizileri).
  - Tek satırlık sarmalayıcı metot/aşırı yükleme yok (`isDarkTheme()` → `Utils.isDarkModeEnabled()`); tekrarlanan
    konum hesabı ortak yardımcıya. Gecikmeli işler token'la (`postAtTime(r, token, t)` + `removeCallbacksAndMessages`)
    iptal edilir, lambda içinde durum kontrolüyle değil. Yakalanan hatalar sessizce yutulmaz, loglanır.
- **Yerel Java kontrolü (push'tan önce):** Gradle çalışmıyor ama `javac` 21 var. Maven Central'dan
  `org/robolectric/android-all/14-robolectric-10818077/android-all-14-robolectric-10818077.jar` (Android sınıfları) indirilip
  `androidx.annotation` için boş stub'larla: `javac -XDshould-stop.ifError=FLOW -XDshould-stop.ifNoError=FLOW -proc:none
  -implicit:none -cp android-all.jar -sourcepath <extensions/*/src/main/java (music/reddit hariç)>:<stub> <değişen .java>`;
  çıktıda yalnızca kendi dosyalarımızdaki "cannot find symbol/does not exist" dışı hatalara bakılır (Kotlin/üretilen sınıflar
  bulunamaz). `-XDshould-stop...` olmadan javac argüman hatalarını (cannot be applied) göstermiyor.
- **Silinemeyen geçici dallar:** `test/feat-external-downloader-quick-download-on-dev`, `test/ccr-511e3576-s4c9y4-on-dev`,
  `test/upstream-dev-ci`, `test/thumbnail-badges-row`.

## İş günlüğü

Bir iş tamamlandığında veya durumu değiştiğinde buraya kısa bir kayıt eklenir ve bu dosya fork'un `main` dalına
commit edilir. Kayıtlar en yeni üstte. Devam eden işler ayrıntılı tutulur; PR'ı birleşen veya bırakılan işler
birkaç satıra indirilip ayrıntısı `docs/is-gunlugu-arsiv.md`'ye taşınır (dosya ~20 KB'ı geçince toplu temizlik).

### 2026-12-07: Interface ambient colors yeni kart düzeninde (upstream issue 6032, PR 6076 açık)

- **Sorun:** YouTube'un yeni A/B kartlarında küçük resmin altını bulanıklaştırıp kart rengine soldurduğu resim (Litho ImageView,
  1260x263, drawable `vsf`): açık temada küçük resmin hemen altında beyaz bant + keskin kenar, koyu temada kartın altında metadata'nın
  arkasında opak panel (ışık kart dolgusunu saydam yaptığı için). Ayrıca kanal sekme çubuğu (Home/Videos/Shorts/Playlists) AppBarLayout
  `offsetTopAndBottom` ile taşındığı için eski konumun ışığıyla kalıyordu.
- **Düzeltme:** `PageAmbientColors`: `thumbnailBlurKind` (aynı satırda üstte küçük resim; bitişikse soldurma, değilse ışıklı sayfada
  çizilmiyor), `ThumbnailBlurFade` ön planı (DST_IN, donanım katmanı); `drawnLocations` + `redrawMoved` (konumu değişen ışıklı görünüm
  yeniden çiziliyor). Test 21.47.483'te, kullanıcı onayladı (#224).
- **PR dalı `fix/interface-ambient-colors-feed-cards`** (`436d78a83`, tek commit, upstream `dev` `81be707c4`), **upstream PR 6076**,
  bakımcı incelemesi bekleniyor. Dala bakımcı push ederse yerel commit'ten önce `origin`'den çekilir. Çalışma dalı
  `fix/interface-ambient-colors-21-49` (teşhis commit'leriyle) geçmiş olarak duruyor. Teşhis yöntemi (probe, Litho drawable dökümü)
  arşivde.

### Önceki işler (özet; ayrıntı `docs/is-gunlugu-arsiv.md`)

Durumlar günlükteki son kayda göre; "birleşti" yazanlar upstream `dev` geçmişinde doğrulandı (2026-12-08).

- **2026-11-29 Interface ambient colors (ana sayfa/kanal ışığı) ve Shorts ambient mode:** Shorts PR 5946 ve sayfalar PR 5968 birleşti
  (bakımcı sadeleştirdi; dersleri Kalıcı notlarda). Çalışma dalı `claude/ambient-colors-continuation-cbu5ph`.
- **2026-11-28 Shorts action buttons (Temiz ekran ve İndir düğmeleri):** PR 5546 birleşti (+ duraklama katmanı düğmeleri varsayılan açık).
- **2026-11-25 Glass menus pil tasarrufu, açılış geçişi, "Lütfen bekleyin" penceresi:** dal `fix/glass-menus-battery-saver` (`2a62a1add`),
  karşılaştırma bağlantısı verildi; Amoled test ortamı ve `morphe-test/settings.json` notları arşivde.
- **2026-11-21 Glass menus alttaki menülerde boşluk:** PR 5128 birleşti. Yorum kutusunda titreme düzeltmesi dal
  `fix/glass-menus-litho-flicker` (`cd16dac28`), bağlantı verildi. RLX tarafı (rlx PR 20, 21) birleşti.
- **2026-11-18 Cam navigasyon çubuğu alt boşluk ve kenar çizgisi:** PR 4975 birleşti; 3 tuşlu gezinmede oda düzeltmesi dal
  `fix/glass-bar-bottom-margin-room` (`a5e186eb9`), bağlantı verildi.
- **2026-11-18 Gönderi çevirisi metin boyutu:** PR 4972 birleşti.
- **2026-11-18 Akış önizlemesinde rozetler ve Daha sonra izle:** PR 4973 birleşti.
- **2026-11-18 Gizli modda cam çubuk (issue 4907):** PR 4971 birleşti.
- **2026-11-15 Cam çubuk bulanık değil (issue 4831):** kod değişikliği yok; Android 14+ ve donanım hızlandırma gerekiyor, bilgi istendi.
- **2026-11-15 YT Music 9.30.53 cam mini oynatıcı (issue 4799):** dal `fix/music-glass-bar` (`9cb462437`); issue upstream 5117 ile düzeldi.
- **2026-11-15 Gönderi indirme düğmesi, farklı diller (issue 4660):** dal `fix/post-image-share-label` (`26618e3a0`), bağlantı verildi.
- **2026-11-15 Canlı yayından sonra Shorts'ta Hız yok (issue 4759):** dal `fix/shorts-live-chat-panel` (`7c346d5fc`), bağlantı verildi.
- **2026-11-15 YT Music Beğenilenler Oynat düğmesi (issue 4693):** dal `fix/music-liked-play-button` (`488dd84c5`), bağlantı verildi.
- **2026-11-15 Kart düzeninde Daha sonra izle düğmesi (issue 4802):** PR 4854 birleşti.
- **2026-11-14 Abonelikler Shorts rafında menü (issue 4814):** hata değil, kullanıcının "Feed flyout menu filter" ayarı; kod değişikliği yok.
- **2026-11-13 Minimal mini oynatıcı cam görünümü:** dal `feat/glass-miniplayer` (`27c6c5c7f`), bağlantı verildi.
- **2026-11-13 Küçük resimde izlenme ve beğeni tek satırda (RYD):** dal `feat/feed-like-count-position` (2 commit), PR'ı kullanıcı açtı.
- **2026-11-07 Hızlı indir kalite menüsü (YTindir):** PR 4539 açıldı, bakımcı düzenledi; upstream `dev`'de görünmüyor. Modda
  `addons/morphe/quick-download-quality-menu.patch` olarak var (yt-morphe).
- **2026-11-07 YouTube Music cam navigasyon çubuğu:** PR 4542 birleşti.
- **2026-11-05 Glass navigation bar düzeltmeleri:** 3 tuşlu gezinmede uzama (issue 4443) PR 4452 ve açık temada Shorts
  beyaz panel PR 4447 upstream `dev`'de birleşti. Test dalları (`test/glass-room-field`, `test/glass-shorts-light`) gereksiz.
- **2026-11-02 Navigation bar cam stili:** PR 4338 (opaklık kaydırıcısı dahil) ve uzamış kapsül düzeltmesi PR 4426
  birleşti. Açık: bir kullanıcıda "tema yaması hariç tutulunca açılışta çökme"; cam koduyla bağı görünmüyor, logcat gerekli.
- **2026-11-02 Copy text (seçilebilir metin):** PR 4317 açıldı, dal `ccr-88e9ea31-1yc38m`. Bağlantılar YouTube'da
  göründüğü gibi kısaltılmış kalıyor (kullanıcı kararı).
- **2026-11-01 Patches update notice, dev sürümleri ayarı:** PR 4178, dal `feat/patch-update-notification`; yorumculara
  yanıt metni verildi.
- **2026-10-29 RYD akış beğeni rozeti kararlılığı:** dal `fix/feed-engagement-counts` (`dd9240f0`), karşılaştırma
  bağlantısı verildi. Yana kaydırmalı raflarda rozet yok (tasarım gereği, eklenmeyecek).
- **2026-10-29 Feed video actions düzeltmeleri:** dal `fix/feed-video-actions` (`a647f8ae`), PR açıldı. Açık: Abonelikler'de
  uzun kalınca kartlar arası boşluk kapanıyor (kaynağı belli değil, muhtemelen upstream "Feed card layout").
- **2026-10-29 Download post images kararsız eşleşme:** dal `fix/post-image-download` (`01b648cf`). Asıl yama ve
  Translate posts PR'ları bakımcı tarafından birleştirildi.
- **2026-10-29 Translate posts:** dal `feat/post-translate` (`c97cc4ef`), birleşti.
- **2026-10-26 Channel search gönderi araması:** dal `feat/channel-search-posts` (`ea883c862`), PR'ı kullanıcı açacaktı.
- **2026-10-23 Download post images:** dal `feat/post-image-download`, PR açıldı ve birleşti.
- **2026-10-22 Search comments:** PR 3942 (dal `ccr-511e3576-s4c9y4`), bakımcı incelemesi bekleniyordu.
- **Fork `dev` dalında upstream'de olmayan 2 commit:** `28efd7a4` (RYD inset thumbnail ve kanal gönderileri),
  `d8d3286f` (Feed video actions yatay ızgara). Kullanıcının mı, çalışma dallarına katılacak mı belli değil.
