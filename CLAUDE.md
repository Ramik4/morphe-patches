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

- **Test APK (her yeni özellik/düzeltmeden sonra sorulmadan hazırlanır):** Kullanıcı Morphe Manager'la yamalanan Actions
  `.mpp`'lerinde (1.49, Patcher 2.0) açılışta çökme yaşadı. Morphe Patches test derlemeleri **Amoled** varyantıdır
  (RLX Patches derlemeleri kullanıcının ana Original BBK varyantı içindir), `publish` kapalı, artifact `test-build`,
  kullanıcının anahtarıyla imzalı. YouTube: `RAMiK4/youtube-morphe` `release.yml`, `morphe=RAMiK4/morphe-patches@<dal>`.
  YouTube Music: `RAMiK4/yt-music-morphe` `release.yml`, aynı `morphe` girdisi + `official_only`.
  Bu oturumdan youtube-morphe'ye push/dispatch izni olmayabilir; o zaman kullanıcıya girdiler verilir.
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
- **Dal silme bu ortamda yapılamıyor:** `git push --delete` 403, REST `DELETE git/refs` "Write access ... not permitted through
  this proxy". Silinecek dallar kullanıcıya liste/komut olarak verilir. 2026-12-08'de verilen liste: `test/*` (16) ve `ci/*` (2);
  kullanıcı silene kadar duruyorlar.

## İş günlüğü

Bir iş tamamlandığında veya durumu değiştiğinde buraya kısa bir kayıt eklenir ve bu dosya fork'un `main` dalına
commit edilir. Kayıtlar en yeni üstte. Devam eden işler ayrıntılı tutulur; PR'ı birleşen veya bırakılan işler
birkaç satıra indirilip ayrıntısı `docs/is-gunlugu-arsiv.md`'ye taşınır (dosya ~20 KB'ı geçince toplu temizlik).

### 2026-12-10: Cam küçük resim rozetleri (PR hazır, kullanıcı açacak)

- **İstek:** akış küçük resimlerindeki süre rozeti, izlenme (Feed view count), beğeni (RYD) ve Daha sonra izle/sıra düğmeleri
  cam navigasyon çubuğu ve cam menüler gibi buzlu cam olsun. Kullanıcı yt-morphe Amoled test derlemesinde (21.49.124, akış
  oynatma açık/kapalı) tümünü onayladı.
- **PR dalı `feat/glass-thumbnail-badges`** (tek commit `98347e506`, upstream `dev` `be3ba4aa3` üzerinde; çalışma dalı
  `claude/keen-ramanujan-ohfa5g` tüm ara commit'lerle duruyor). Yeni yama "Glass thumbnail badges", ayar `morphe_feed_glass_badges`
  (FEED_THUMBNAILS, varsayılan kapalı, yeniden başlatma, Android 12+, `GlassMenusAvailability`). Köşeler cam açıkken yüksekliğin
  %30'u. Ek düzeltme: çoklu resimli gönderilerde Daha sonra izle düğmesi (`hasHorizontalList`).
- **Yöntem:** küçük resim bulanık `RenderNode`'a kaydedilip rozet şekline kırpılır (ton, parlama, ince düz kenar);
  `RedrawWatcher` resim yüklenince kartı yeniden çizdirir. Yeni düzende süre rozeti ayrı host değil, küçük resim boyutundaki
  Litho host'un drawable'ları: obfuscated alanlarda yansıma ile `callback == host` drawable yolları bulunur (sıralı liste,
  yoksa arka plan yazının üstüne çizilir). Akış oynatmada video pencerenin altında SurfaceView: `BlurRegion` pencere bulanığı,
  video gösterilmeden önce küçük resim bulanığına düşer. Oynatıcının kendi süre rozeti (liste altındaki ayrı view) camdan
  görünüyordu; CLEAR işe yaramadı, rozet pencerede bulunup alpha 0 yapılır, onu gizleyen kart cam çizmeyince geri açılır.

### 2026-12-08: YouTube Music cam navigasyon çubuğu düzeltmeleri (upstream PR 6102 açık)

- **PR dalı `fix/music-glass-navigation-bar`** (tek commit `42e384049`, upstream `dev` `9c6044fff` üzerinde; çalışma dalı
  `claude/youtube-music-glass-navbar-spakht` aynı commit'te). PR dalları `fix/`/`feat/` adlı olur, `claude/` değil. Kullanıcı
  yt-music-morphe Amoled test derlemesinde tümünü onayladı; **upstream PR 6102** açıldı, bakımcı incelemesi bekleniyor.
  Dala bakımcı push ederse yerel commit'ten önce `origin`'den çekilir.
- **Seçili düğme:** `pivot_bar` Material `TabLayout`; uygulama seçimi yalnızca simgeyle gösteriyor (9.49.51'de `hjn.g(String)`,
  A/B bayrağı kapalıyken açılışta hiçbir sekme `isSelected` değil, sadece dokunuşta seçiliyor). Yeni kanca
  `NavigationButtonIconsFingerprint` (`matchOrNull`, eski sürümlerde `isSelected`'e düşer) → `navigationButtonIconSet(View, Z)`.
- **Ripple taşması:** `tabUnboundedRipple="true"`; maskesiz ripple arka planı olan ata (cam çubuk) üzerine çiziliyordu.
  Düğmelere gösterge şeklinde maskeli `RippleDrawable` veriliyor, cam kapanınca uygulamanınki geri konuyor.
- **Yeni ayarlar:** "Full width" (varsayılan açık, kapsül genişlik ayarı kadar), "Round" (varsayılan 0.3, açıkken 0.5 kenar).
  Kenar parlaklığı (çubuk ve mini oynatıcı) varsayılanı %30. Paylaşılan koda küçük ekler: `GlassCapsuleDrawable.getIndicatorBounds`,
  yarıçap değişince yolun yeniden kurulması, `getButtonsLayout(..., fullWidth)`, önizlemede `isFullWidth`/seçili düğme.
- **Yatay:** kapsül en fazla mini oynatıcı kartı kadar (`mini_player` ölçülüp pencere genişliğiyle saklanıyor).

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

Upstream PR durumları 2026-12-08'de doğrulandı (6076 ve 6102 dışında açık PR yok).

- **2026-11-29 Interface ambient colors (ana sayfa/kanal ışığı) ve Shorts ambient mode:** PR 5946 ve 5968 birleşti (bakımcı
  sadeleştirdi; dersleri Kalıcı notlarda).
- **2026-11-28 Shorts action buttons (Temiz ekran ve İndir düğmeleri):** PR 5546 birleşti.
- **2026-11-25 Glass menus pil tasarrufu, açılış geçişi, "Lütfen bekleyin":** PR 5324 birleşti. Amoled test ortamı ve
  `morphe-test/settings.json` notları arşivde.
- **2026-11-21 Glass menus:** PR 5107 (asıl yama), 5128 (alttaki menülerde boşluk), 5130 (yorum kutusunda titreme) birleşti.
  RLX tarafı (rlx PR 20, 21) birleşti; RLX kendi Glass menus'unu taşıyor, Morphe ile eşitlenirken kaldırılmalı (arşivde).
- **2026-11-18 Cam navigasyon çubuğu:** PR 4975 (alt boşluk, kenar çizgisi), 4991 (3 tuşlu gezinmede oda), 4971 (gizli mod,
  issue 4907) birleşti.
- **2026-11-18 Gönderi çevirisi metin boyutu:** PR 4972 birleşti.
- **2026-11-18 Akış önizlemesinde rozetler ve Daha sonra izle:** PR 4973 birleşti.
- **2026-11-15 Cam çubuk bulanık değil (issue 4831):** kod değişikliği yok; Android 14+ ve donanım hızlandırma gerekiyor.
- **2026-11-15 YT Music 9.30.53 cam mini oynatıcı (issue 4799):** dal `fix/music-glass-bar`, PR açılmadı; issue upstream 5117 ile düzeldi.
- **2026-11-15 Gönderi indirme düğmesi, farklı diller (issue 4660):** PR 4864 birleşti.
- **2026-11-15 Canlı yayından sonra Shorts'ta Hız yok (issue 4759):** PR 4893 birleşti.
- **2026-11-15 YT Music Beğenilenler Oynat düğmesi (issue 4693):** PR 4857 birleşti.
- **2026-11-15 Kart düzeninde Daha sonra izle düğmesi (issue 4802):** PR 4854 birleşti.
- **2026-11-14 Abonelikler Shorts rafında menü (issue 4814):** hata değil, kullanıcının "Feed flyout menu filter" ayarı.
- **2026-11-13 Glass minimal miniplayer:** PR 4801 birleşti.
- **2026-11-13 Küçük resimde izlenme ve beğeni tek satırda (RYD):** PR 4776 birleşti.
- **2026-11-07 Hızlı indir kalite menüsü (YTindir):** PR 4539 birleşmeden kapandı. Modda
  `addons/morphe/quick-download-quality-menu.patch` olarak var (yt-morphe).
- **2026-11-07 YouTube Music cam navigasyon çubuğu:** PR 4542 birleşti.
- **2026-11-05 Glass navigation bar düzeltmeleri:** PR 4452 (3 tuşlu gezinmede uzama, issue 4443) ve 4447 (açık temada Shorts
  beyaz panel) birleşti.
- **2026-11-02 Navigation bar cam stili:** PR 4338 ve 4426 birleşti. Açık: bir kullanıcıda "tema yaması hariç tutulunca açılışta
  çökme"; cam koduyla bağı görünmüyor, logcat gerekli.
- **2026-11-02 Copy text (seçilebilir metin):** PR 4317 birleşti.
- **2026-11-01 Patches update notice:** PR 4178 birleşti.
- **2026-10-29 RYD akış beğeni rozeti kararlılığı:** PR 4176 birleşti. Yana kaydırmalı raflarda rozet yok (tasarım gereği).
- **2026-10-29 Feed video actions düzeltmeleri:** PR 4172 birleşti. Açık: Abonelikler'de uzun kalınca kartlar arası boşluk
  kapanıyor (kaynağı belli değil, muhtemelen upstream "Feed card layout").
- **2026-10-29 Download post images eşleşme:** PR 4167 birleşti.
- **2026-10-29 Translate posts:** PR 4163 birleşti.
- **2026-10-26 Channel search gönderi araması:** PR 4078 birleşti.
- **2026-10-23 Download post images:** PR 3966 birleşti.
- **2026-10-22 Search comments:** PR 3942 birleşti.
- **Ekim ortası:** Feed video actions (3758), Feed view count (3862), RYD feed like count (3786), Quick download on tap (3883),
  Shorts menüsünde hız (3982) ve indirme (4099), diğer küçük düzeltmeler (3874, 3875, 3882, 3902) birleşti.
- **Fork `dev` dalında upstream'de olmayan 2 commit:** `28efd7a4` (RYD inset thumbnail ve kanal gönderileri),
  `d8d3286f` (Feed video actions yatay ızgara). Kullanıcının mı, çalışma dallarına katılacak mı belli değil.
