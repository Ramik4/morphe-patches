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

### 2026-12-07: Interface ambient colors ana sayfa/Abonelikler'de parça parça (upstream issue 6032, PR 6076)

- **Bildirim:** YouTube 21.49.124, 2.6.0-dev.3, açık tema. Işık kartların arasında görünüyor, küçük resimlerin altındaki başlık
  alanları beyaz/gri bant (keskin kenar, avatarın ortasında bitiyor; mor avatarlı kartta lavanta). Başka kullanıcı: "feed
  videoları otomatik oynarken".
- **Tahmin:** upstream `bd2d77548` (4 Aralık, dev.3'te): "Feed card layout" Default'ta yeni A/B kartlarına bulanık arka plan
  yerine avatar parıltısı (`setEnableColorSampledBackground` + `setEnableMetadataBackground`) veriyor; bu arka planlar opak,
  Litho renk kancamız düz renk görmediği için saydam yapılamıyor. "Cards with avatar glow" düzeni de aynı olmalı.
- **Dal `fix/interface-ambient-colors-21-49`** (upstream `dev` `b0b5a895f`): commit `61e6baa0a` yalnızca teşhis: ışıklı sayfada 2 sn'de
  bir geniş görünümlerin arka planı ve alanlarındaki (Litho mount) drawable'lar ("Page ambient colors DEBUG dump"), geniş Litho
  renk kararları ("Page ambient colors DEBUG litho color:"). Test APK yt-morphe run 47845561960 (#217, 21.47.483). Kullanıcı
  Feed card layout'u "Cards with avatar glow" yapıp log alacak.
- Kullanıcı: issue'da düzen "Cards" (avatar parıltısı değil). Test #217 logu (yalnızca koyu tema, açık tema rengi özel `#F0F0F0`):
  kart dolgusu `vvr` ff212121 → 2cffffff doğru; ekranda koyu temada başlık bandı 393836 (doğru), altındaki yuvarlak metadata paneli
  232220 opak; açık temada küçük resim altında dddddd→fbfbfb opak dikey gradyan, altında keskin kenar. Kart host'ları `hfh`,
  metin `hpc` drawable'ı taşıyor, gradyan Litho renk kancasına gelmiyor. Commit `3a9ed3ed1`: dump `hfh` içini (iç drawable,
  Paint/Shader, renk alanları) yazıyor. Test APK run 47856443082 (#218); açık temada log istenecek.
- Test #218 logları (açık tema feed oynatma kapalı/açık, koyu): kart dolgusu `vvr` (APK'da yalnızca düz renk + köşe; `vjp` köşe
  ayarı, native UPB mesajı) ffffffff → SEE-THROUGH doğru. Açık temada küçük resmin altındaki ~264 px gri→beyaz (dd→fb) opak bant
  ne kart host'unun ne de genişliği yarıdan büyük bir drawable'ın içinde: başka görünüm (ImageView içeriği, foreground?) çiziyor.
  Commit `1268b6de8`: ilk küçük resmin 40/150/300 px altında probe (çizim sırasıyla görünümler, bg/fg/image, Litho drawable'ları,
  ekrandaki renk). Test APK run 47862960661 (#219).
- Test #219 probe: bant, küçük resmin hemen altındaki 1260x263 **ImageView** (Litho bitmap drawable `vsf`): yeni A/B kartlarının küçük
  resmin altını bulanıklaştırıp kart rengine soldurduğu resim. Kart dolgusu saydam olunca açık temada beyaz bant + keskin kenar.
  Commit **`8c166ac07`** (teşhis kodu çıktı, dosya upstream + düzeltme): ışıklı sayfada sayfa genişliğinde, alçak (≤ genişliğin %30'u),
  aynı satırda bir küçük resmin hemen altındaki ImageView'e `ThumbnailBlurFade` ön planı (DST_IN dikey gradyan, %15'ten sonra
  saydamlaşıyor) + donanım katmanı; Litho görünümü başka resme kullanınca kaldırılıyor. Debug log "Page ambient colors fades a
  thumbnail blur:". Test APK run 47878630365 (#220).
- Test #220: açık temada Ana sayfa düzeldi, Music sekmesindeki kartlarda kesik sürüyor (soldurma uygulanmamış); koyu temada
  metadata paneli kullanıcıya göre iyi. Log gelmedi. Tahmin: resim yerleşimden sonra yükleniyor, `getDrawable() == null` iken atlanıyordu.
  Commit `6c062d60b`: drawable şartı kaldırıldı. Test APK run 47884651320 (#221).
- Kullanıcı: koyu temadaki yuvarlak metadata paneli iyi DEĞİL, düzeltilecek. #220 logları: açıkta 30 soldurma, koyuda hiç yok.
  Koyu ekranda panel opak nötr 212121→2b2b2b (üstü ve altı ışıklı); Litho renk kancasındaki ff212121→2cffffff bu değil. Commit
  `120576845` (teşhis, #221 üstüne): küçük resmin 150/300/380/450 px altında, kenarda ve ortada probe + geniş Litho renk kararları.
  Test APK run 47888188469 (#222): koyu temada log istenecek (açık temada #221 kontrolü de bu derlemede).
- Test #222 koyu tema probe: panel de aynı bulanık resim (1260x263 ImageView `vsf`), ama kartın en altında (kart 944-1390, resim
  1127'de, clipToOutline'lı host içinde), küçük resme bitişik değil, bu yüzden tanınmıyordu. Commit **`28c19e5bb`** (teşhis kodu
  yine çıktı): `thumbnailBlurKind`: aynı satırda üstte küçük resim varsa bitişikse BLUR_BELOW_THUMBNAIL (soldurma), değilse
  BLUR_BEHIND_METADATA (ışıklı sayfada hiç çizilmiyor, CLEAR). Test APK run 47911824655 (#223).
- Test #223: metadata paneli onaylandı. Yeni sorun (eskiden de vardı): kanal sekme çubuğu (Home/Videos/Shorts/Playlists) kaydırınca
  ışıksız (açıkta düz açık, koyuda siyah), dururken ışığın en üst hâli. Sebep (koddan): AppBarLayout görünümleri
  `offsetTopAndBottom` ile taşıyor, sarmalayıcı yeniden çizilmiyor, ışık eski pencere konumunda kalıyor. Commit `e096a1e7e`: `drawOverlay`
  çizildiği konumu kaydediyor (`drawnLocations`), onPreDraw'da konumu değişen görünüm invalidate (`redrawMoved`). Test APK #224.
- **Kullanıcı onayladı (#224, 2026-12-08):** sekme çubuğu ve yeni kart düzeni düzeldi. Temizlik (debug log, alanlar sınıf başına,
  statik `DST_IN`, `drawOverlay` javadoc'u yerinde). PR dalı **`fix/interface-ambient-colors-feed-cards`** (`436d78a83`, tek commit,
  upstream `dev` `81be707c4` üzerinde, çakışmasız); çalışma dalı `fix/interface-ambient-colors-21-49` geçmiş olarak duruyor. Derleme
  kontrolü test APK run 47940546745 (#225). Karşılaştırma bağlantısı verildi (Closes 6032), PR'ı kullanıcı açacak.
- **PR açıldı (2026-12-08): upstream PR 6076** (dal `fix/interface-ambient-colors-feed-cards`), bakımcı incelemesi bekleniyor. Dala
  bakımcı push ederse yerel commit'ten önce `origin`'den çekilir.

### 2026-11-29: Ana sayfa ve kanal sayfasında ortam renkleri

- **İstek:** "Sen" sekmesindeki avatar renk gradyanı gibi; ana sayfada görünen küçük resimlerden, kanal sayfasında
  banner/avatardan renkler sayfanın üstünden yayılsın.
- **Commit `3513f6478`** (dal `claude/fervent-bohr-h6pyfy`, upstream `dev` `9586ffd37` / v2.5.0-dev.5 üzerinde):
  `ambientlight/PageAmbientColors`, Ambient mode yamasında yeni ayarlar `morphe_ambient_home_page`,
  `morphe_ambient_channel_page` (Android 8+, varsayılan kapalı). `addBrowseIdHook` ile sayfa türü; pencereyi dolduran
  en büyük görünür RecyclerView sayfa listesi sayılıyor, arka planı orijinali + iki radyal gradyan çizen drawable'la
  sarılıyor. Renkler `PixelCopy` (pencere, 48 px genişlik) ile, bizim ışığa benzeyen pikseller hariç, ton histogramından.
  Ana sayfa sabit, kaydırma durunca (450 ms) renk değiştiriyor; kanal ışığı içerikle kayıyor. Üst çubuk
  (`NavigationBar.getToolbarLayout`, yeni) ışığın üst kısmını gösteriyor. Debug log: "Page ambient colors".
- Test APK yt-morphe run 46271166362 (#171); yerelde derlenmedi. Cihaz denemesi bekleniyor (Litho kartların opak
  arka planı ışığı örtebilir, üst çubuğun rengi iç görünümden geliyor olabilir: loga bakılacak).
- Test #171: çalışıyor ama yetersiz. Log: kanal listesi 1260x2317, başlık (banner/avatar) listenin dışında, renk ilk
  videodan geliyordu; kanal sekmeleri ve ana sayfa üst sekmeleri ayrı listeler, ışık yalnızca ilk listede; sekme şeridi
  opak. İstekler: ekranın en az ortasına kadar, tek/birkaç baskın renkten "premium" yansıma.
- **Commit `d83a055e4`:** ışık artık browse fragment'ın kök görünümünde (yeni kancalar `addBrowseFragmentHook`,
  `addBrowseViewHook`: onCreateView dönüşü), tüm sekmeleri kapsıyor; içinde sayfa renginde opak (`ColorDrawable`/
  `GradientDrawable`) arka planlar şeffaf yapılıyor (yerleşim değişince yeniden). Çizim pencere koordinatında, üstten
  yüksekliğin %72'sine: dikey yumuşak düşüş + sol üst parlaklık + gerekirse sağ üstte ikinci renk. Akış sayfaları:
  FEwhat_to_watch, FEsubscriptions, FEtrending, FEexplore. Kanal rengi araç çubuğunun altından genişliğin yarısı kadar
  bölgeden, yalnızca ilk 5 sn. Debug log: "Page ambient colors cleared: N kept backgrounds: [...]" (temizlenmeyen
  geniş arka planlar). Test APK yt-morphe run 46278228835 (#172).
- Test #172: ışık hiç yok, logda hiç `PageAmbientColors` satırı yok (yeni kancalar ya da eşleştirme çalışmadı;
  sebep bilinmiyor). Üst çubuktaki cam bulanıklık YouTube'un kendi davranışı (kaydırınca), kullanıcı memnun.
  Kanal rengi örneği için kullanıcı "Sen" sekmesi ekran görüntüsü verdi (yeşil, sol üstten, ekranın ~%55'ine).
- **Commit `e9159c1d0`:** her kancaya debug log ("Page ambient colors browse id:", "... view created:"); görünüm
  bulunamazsa fragment'ın View alanlarından yansıma ile (en büyükler arasında en derindeki, kap değil), 200 ms
  aralıkla 15 deneme. Test APK yt-morphe run 46280239820 (#173).
- Test #173 logu: "browse id: ... fragment: String" — setter'daki `findFreeRegister` yazmacı `p0` ile çakışıyor,
  `p0` String oluyor. onCreateView kancası çalışıyor (CoordinatorLayout, fragment `muw` ana/Sen, `mts` kanal).
- **Commit `823c270b6`:** `addBrowseFragmentHook` browse id okunmadan önceye (`browseIdInsertIndex - 2`) ekleniyor,
  `browseIdInsertIndex` bir artırılıyor. Test APK yt-morphe run 46283845659 (#174).
- Test #174: renkler doğru. Sorunlar: kaydırırken renk ilk küçük resimde kalıyor (yalnızca durunca, yavaş değişiyor),
  kaydırınca kategori şeridi siyah (log: `frosted_top_bar_backdrop` bulanıklığı listeyi bulanıklaştırıyor, ışığı değil),
  ışık fazla güçlü, yatayda ışığın sonu keskin (köşe radyal gradyanı genişlikten büyük, `reach`'te kesiliyor),
  "Sen" sekmesinde ana sayfa ışığı kısa süre görünüyor (sayfadan çıkarken eski browse id de yeniden veriliyor).
- **Commit `ac5e757d9`:** yalnızca son browse id'si verilen fragment parlıyor (`currentFragmentRef`, değişince eski ışık
  hemen kayboluyor); kaydırırken 250 ms'de bir örnekleme (önce yalnızca duruşta), geçiş 500 ms; koyu pikseller (v<0.28)
  ve ışığa yakın pikseller (48) sayılmıyor (eski renkte takılmasın); `frosted_top_bar_backdrop` arka planı sarılıp ışık
  SRC_ATOP ile üstüne; araç çubuğu sayfanın içindeyse ışık ikinci kez çizilmiyor; güç 0xD8→0xB8, köşe 0xA0→0x78;
  radyal gradyanlar dikey ölçekle `reach` içinde bitiyor. Test APK yt-morphe run 46291526363 (#175).
- Test #175: renk geçişleri onaylandı. Sorunlar: kaydırma başında ve sekme geçişinde bir kare ışıksız (log: YouTube
  `frosted_top_bar_backdrop` arka planını kaydırmada yeniden atıyor; ana sayfa her sekme dönüşünde yeniden oluşuyor,
  yeni ışık renksiz başlıyordu), Shorts rafı ve Abonelikler kanal çubuğu siyah (Litho dolguları), kanal araç çubuğu
  kaydırınca saydam kalıyor (silinen arka plana YouTube alfa veriyordu), bildirim rozetinde siyah halka, kanal Hakkında
  araç çubuğu siyah. İstek: ışık ekranın ~3/4'üne yumuşak insin; ayar tek olsun, Genel'de tema renklerinin üstünde.
- **Commit `11faa2f8e`:** arka planlar silinmiyor, sarılıyor (`ColorLight` ColorDrawable alt sınıfı, renk/alfa asıl
  drawable'a gidiyor; diğerleri `ToolbarLight`), ışık SRC_ATOP ile üstlerine; düzende eşzamanlı, her karede (OnPreDraw)
  YouTube'un yeniden attığı arka planlar tekrar sarılıyor. Yeni ışık son sayfanın renkleriyle başlıyor. Litho: Ambient
  mode'un Litho renk kancası (`AmbientLightController.getLithoColor`) önce `PageAmbientColors.getLithoColor`'a soruyor:
  sayfa renginde geniş dolgular parlayan sayfadaysa saydam (bağlanmamışsa bekletilip OnPreDraw'da yeniden). Rozet
  halkası (`new_content_count/dot`) kaldırılıyor. REACH 0.86, uzun yumuşak düşüş. Tek ayar `morphe_interface_ambient_colors`
  ("Interface ambient colors"), `ThemePatch` finalize'da tema renkleri kategorisinin başına (`themeColorLeadingPreferences`).
  Test APK yt-morphe run 46300237256 (#176).
- Test #176: titreme, yayılma, rozet halkası, ayar yeri onaylandı. Hâlâ: Shorts rafı/Abonelikler kanal çubuğu siyah
  (Litho kancası logda hiç görünmüyor; eşik ±12 dardı), kanal araç çubuğu kaydırınca saydam (log: `Toolbar` ColorDrawable
  sarılıyor; YouTube'un tasarımı saydam çubuk + bulanıklık), Hakkında araç çubuğu siyah (görünüm arka planı değil,
  muhtemelen appbar `kbl` dolgusu), "Sen"e geçişte anlık keskin kesik (sayfa dışındaki araç çubuğuna düz ışık), kanal
  sayfasında durum çubuğu siyah.
- **Commit'ler `d97d7de14`, `28b371506`:** kanal sayfalarında üstteki `Toolbar` her zaman sayfa rengi + ışıkla dolu
  (`makeOpaqueToolbar`, opak `ColorLight`/`ToolbarLight`; yatayda bannerın üst kısmını örtebilir); sayfa dışında ışık
  yalnızca SRC_ATOP (keskin kesik gitmeli); durum çubuğu rengi sayfa rengindeyse saydam yapılıp pencere arka planına
  (decor) yalnızca sayfanın dışında ışık; Litho: `AmbientLightMath.seeThroughColor` (izleme sayfasıyla aynı kural),
  ana iş parçacığı dışından gelenler bekletiliyor, debug log "Page ambient colors Litho fill:". Ayar açıklaması
  yenilendi. Test APK yt-morphe run 46306100899 (#177).
- Test #177: Shorts rafı, kanal çubuğu, kanal araç çubuğu ve Hakkında onaylandı. Kanal durum çubuğu hâlâ siyah,
  "Siz"e geçişte kesik duruyor (kullanıcı: kendi rengi olduğu için bırakılabilir). İstek: üstte toplam ~%80.
- **Commit `7d647da80`:** üstte dikey 0xA8 + köşe 0x60 (~%80); alt çubukta Ana sayfa/Abonelikler dışında bir sekmeye
  geçilince (`NavigationBar` dinleyicisi, `navigatingAway`) ışık browse id gelmeden kapanıyor; CoordinatorLayout/
  CollapsingToolbarLayout/AppBarLayout'un arka plan dışındaki sayfa renginde ColorDrawable alanları (durum çubuğu
  dolgusu) alfa 0. Debug log: "Page ambient colors status bar:", "Page ambient colors scrims of". Test APK run
  46309874700 (#178).
- Test #178: Siz'e geçişte ilk karede keskin kesik sürüyor (ayar kapalıyken de var mı sorulacak), kanal durum çubuğu hâlâ siyah
  (ekran görüntüsünde saf siyah, ışık y≈147'den başlıyor), log dosyası gelmedi. İstek: üstte ~%85; Shorts üst/alt çubukları.
- **Commit `c4080d7ef`** (yeni oturum dalı **`claude/ambient-colors-continuation-cbu5ph`**, `7d647da80` üzerinde): dikey 0xB8 + köşe
  0x70 (~%85); sayfanın üstünden yukarıda kalan görünümlerin (ataları, kardeşleri) sayfa renginde arka planları sarılıyor,
  ışık yalnızca sayfanın dışında (`outsidePage`, asıl arka plan sayfanın altında da çiziliyor); scrim adaylarına DrawerLayout/
  Insets eklendi. Debug log: "Page ambient colors status bar band:" (durum çubuğu bandındaki görünümler), Shorts açılınca
  "Page ambient colors Shorts status bar:/bottom:" (Shorts çubukları için teşhis, henüz ışık yok). Test APK yt-morphe run
  46353420291 (#179).
- Test #179 logu: durum çubuğunu YouTube'un `global_status_bar_view`'ı (1260x147, her şeyin üstünde, ana sayfada 0x99/0xFF siyah,
  kanalda 0) çiziyor; bizim sarmalayıcı yeniden çizilmediği için koyu/eski renkte kalıyordu (ana sayfa da etkilendi). Kanal
  rengi kaydırınca videolardan alınabiliyordu (başlık listenin içinde). "Siz" kesiği YouTube'un kendisi (ayar kapalıyken de var).
  Shorts: video çevresi `fragment_container_view` vb. siyah ColorDrawable, alt çubuk arkası `slim_status_bar_player_container`.
- **Commit `a35e194fd`:** `global_status_bar_view` ışıklı sayfada hiç çizilmiyor (`hiddenWhenLit`), altındaki ışık görünüyor; sayfa
  dışı sarmalayıcılar ışık değişince invalidate ediliyor; kanal sayfası bir kez kaydırılınca bir daha örneklenmiyor
  (`channelScrolled`). Yeni `ShortsAmbientColors`: ekran ortasındaki video yüzeyinden (PixelCopy/TextureView) 400 ms'de bir üst ve
  alt kenar rengi; pencere genişliğinde siyah arka planlar (`BarLight`, ColorDrawable alt sınıfı) videonun üstünde/altında
  videodan uzaklaştıkça azalan ışık (0xD0→0x58), alt çubuğun arkası dahil. Debug log: "Shorts ambient colors video:".
  Test APK yt-morphe run 46365943229 (#180).
- Test #180: durum çubuğu onaylandı (ana sayfa ve kanal). Sorunlar: kanal rengi önceki sayfada takılıyor (log: kanalda hiç
  örnek alınmıyor; `channelScrolled` pencerenin her kaydırma olayıyla, yüklenirken de, açılıyordu), açılışta kısa süre karışık
  renkler (araç çubuğu ışıksız), Shorts'ta video yüzeyi tüm alanı kaplıyor (`SurfaceView 0,147-1260,2590`): siyah bantlar
  videonun içinde, yalnızca durum çubuğu ve alt çubuk arkası renkleniyordu.
- **Commit `6e825113a`:** kanal kaydırması banner'dan (sayfa genişliğinin %90'ı geniş en büyük ImageView) anlaşılıyor, ilk
  konumundan yukarı kaydıysa veya listeden çıktıysa örnek yok; kanalda örnekler 14 sn'ye kadar (`CHANNEL_SAMPLES_MS`).
  onPreDraw'da araç çubuğu sarılmamışsa sarılıyor. Shorts: 24x96 örnekte videonun kendi siyah satırları (her kanal ≤18)
  bulunuyor, renk resmin kenarından; ışık video yüzeyinin `ViewOverlay`'ine (`VideoBarsLight`) ve arkadaki siyah
  arka planlara aynı pencere koordinatlarında çiziliyor. Test APK yt-morphe run 46374722381 (#181).
- Test #181: kanal rengi onaylandı. Shorts: tam 9:16 videolarda durum çubuğu ve alt çubuk arkası 0x0f0f0f kalıyor (log:
  `slim_status_bar_player_container` arka planı YouTube tarafından yeniden atanıyor, `pane_fragment_container`'ı sayfa kodu
  ColorLight ile yeniden sarıyordu; durum çubuğu bandı muhtemelen CollapsingToolbarLayout'un kendi scrim'i). Kaydırırken bant
  ışığı diğer Short'un resminin üstüne biniyordu. Soğuk açılışta bazen üst kısım (araç çubuğu + durum çubuğu) ışıksız kalıyor.
- **Commit `4d9cbfa3e`:** Shorts: videonun ataları her tick'te sarılıyor, sayfa kodu `BarLight`'a dokunmuyor
  (`isShortsLight`), `toolbar_container`'ın koyu ColorDrawable alanları (scrim) `BarLight` ile değiştiriliyor (log "Shorts
  ambient colors status bar scrim:"); her karede video konumu izleniyor, hareket ederken ve duruştan 350 ms sonrasına kadar
  bant ışığı çizilmiyor ve örnek alınmıyor. Sayfa: ışıksız çizilmiş sarmalayıcılar (`drewUnlit`) renk gelince yeniden çiziliyor.
  Test APK yt-morphe run 46422796477 (#182).
- Test #182: kaydırmada binme daha iyi (kalabilir). Shorts durum çubuğu ve alt şerit hâlâ 0x0f0f0f; soğuk açılışta üst kısım
  (0-315 px) hâlâ ışıksız. Log: "status bar scrim" satırı yok; alt şeridi cam çubuk kendisi boyuyor
  (`GlassCapsuleDrawable` STYLE_DARK_PLAYER `drawColor(darkPlayerBarColor)`).
- **Commit `79ad4871d`:** `GlassCapsuleDrawable.Host.drawDarkPlayerBar` (varsayılan drawColor), YouTube host'u ardından
  `ShortsAmbientColors.drawBarGlow` çağırıyor. Shorts: `appbar_layout`/`toolbar_container`'ın Drawable tipindeki tüm alanları
  (arka plan hariç, ör. AppBarLayout status bar foreground) `ScrimLight` ile sarılıyor (katman + SRC_ATOP ışık); log "Shorts
  ambient colors bar drawable:". Sayfa: AppBarLayout'un Drawable alanları `ToolbarLight` ile (arka planı değil, YouTube kendi
  türüne çevirebilir), ışıksız çizildiyse renk gelince yeniden; log "Page ambient colors app bar drawable:". Tahmin: üstteki
  0x0f bant AppBarLayout'un status bar foreground'u. Test APK yt-morphe run 46485207850 (#183).
- Test #183: çökme yok, iki sorun da sürüyor. Log: AppBarLayout'ta Drawable tipli alan yok (tahmin tutmadı), Shorts'ta yalnızca
  `MainCollapsingToolbarLayout.h` (ColorDrawable) sarıldı. Durum çubuğu bandını kimin boyadığı hâlâ bilinmiyor.
- **Commit `b7a7d1a71`:** teşhis: `PageAmbientColors.probe` bir noktadaki görünümleri çizim sırasıyla (arka plan, sarmalayıcının
  aslı, "unlit") ve PixelCopy ile ekrandaki rengi yazıyor: sayfa ışıklandıktan 3 sn sonra durum çubuğu ve üst çubuk, Shorts
  açıldıktan 2,5 sn sonra durum çubuğu ve alt çubuk; "Shorts ambient colors state:". Shorts ışığı ekran kenarında 0x58→0x90.
  Test APK yt-morphe run 46513172841 (#184). Litho yol logları bu iş için gerekmiyor (kullanıcıya söylendi).
- Test #184 logu (Shorts probe): durum çubuğunda en son çizilenler `toolbar_container` (CTL `h` scrim'i ScrimLight) ve
  `global_status_bar_view` (0); ekran 0x0f0f0f, yani videonun üstündeki BarLight'lardan sonra biri koyu dolgu çiziyor (kim olduğu
  kesinleşmedi). Alt şeritte son çizen cam çubuk (`drawDarkPlayerBar`); renkler gelince `pivot_bar` yeniden çizilmiyordu
  (`invalidateAll` onu kapsamıyordu). Sayfa probe'ları hep ışıklı, soğuk açılış sorunu bu logda görülmedi.
- **Commit `2eedbe6ad`:** cam çubuk `drawBarGlow`'da hatırlanıp renk değişince invalidate ediliyor; durum çubuğu bandı
  (`getSystemWindowInsetTop`) pencerenin (decor) `ViewOverlay`'inde `StatusBarLight` ile siyah + üst renk ışığı olarak her şeyin
  üstüne çiziliyor (yalnızca Shorts ışığı açıkken). Test APK yt-morphe run 46522480721 (#185).
- Test #185: Shorts durum çubuğu ve alt şerit onaylandı, kaydırmada sorun yok. Soğuk açılışta üst kısım hâlâ ışıksız ama logdaki
  probe'lar (3 sn sonra, ekran ortası) ışıklı gösteriyor: ne zaman/nerede ışıksız olduğu bilinmiyor. Bannersız kanalda renk önceki
  sayfada kalıyordu (log: "too little color 9.1 of 1152", eşik %1; avatar koyu sayfada küçük).
- **Commit `85f022d73`:** bannersız kanalda örnek alanı avatar (alandaki en büyük kare ImageView, genişliğin %8-45'i); soğuk açılışta
  ilk sayfa için 0,5/1,5/6/12 sn'de üç x konumunda (kenarlar ve orta) durum çubuğu/üst çubuk probe'u ("probe cold start ...").
  Test APK yt-morphe run 46611944138 (#186). Kullanıcı isteği: soğuk açılış çözülemezse kod toplanıp PR açılacak.
- Test #186 (ekran görüntüsü: yükleme iskeleti görünürken yalnızca üst panel 0-315 px 0x0f, altı ışıklı). Log: 500 ms'de pencerede
  her şeyden sonra çizilen tam pencere `6:FrameLayout` (ColorLight ff0f0f0f, `glowAroundPage` sarmış, `outsidePage`), 1500 ms'de
  yok ve üst ışıklı. Bannersız kanallarda örnek alanı değişmemiş (1152 piksel): avatar ImageView değil (Litho), `findAvatar` boşa;
  renkli avatarlarda "too little color" 7-9 (eşik 11,5), gri avatarlarda ~0-1.
- **Commit `a42e2ab2e`:** sayfadan sonra (üstünde) çizilen sarmalayıcılara `outsidePage` verilmiyor (`isDrawnAfter`), tüm ışık
  üstlerine; kanalda renk eşiği %0,3; kanal kendi rengini hiç almazsa son örnekten sonra ışık sönüyor (`fadeOut`, log "no colors,
  fading out"), önceki sayfanın rengi kalmıyor. Test APK yt-morphe run 46624905624 (#187).
- Test #187: bannersız kanalda avatar rengi onaylandı. Gri avatarda sönme çok geç (~15 sn). Soğuk açılışta yükleme iskeleti
  görünürken üst panel hâlâ ışıksız (içerik yüklenince düzeliyor); log: 500 ms'de probe artık ışıklı. Kullanıcı kararı: böyle
  gönderilebilir.
- **PR dalı `feat/interface-ambient-colors`** (`badeaddef`, tek commit, upstream `dev` `3e9dc1f64` üzerinde, çakışmasız): teşhis
  kodu (probe, collectBand, logShortsBars, soğuk açılış probe'ları) çıkarıldı, gri kanalda sönme 3,5 sn'de (`CHANNEL_NO_COLORS_MS`),
  ayar açıklamasına Shorts eklendi. Çalışma dalı `claude/ambient-colors-continuation-cbu5ph` (`chore` commit'iyle aynı kod).
  Test APK yt-morphe run 46628429273 (#188). Karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak.
- Test #188: Shorts'a girip çıktıktan sonra ana sayfa üst kısmı (durum + üst çubuk + kategori, 0-483 px) 0x0f. Log: Shorts
  `MainCollapsingToolbarLayout.g` (yeni, ColorDrawable) ve `.h`'yi ScrimLight ile sarıyor, kapanınca geri verilmiyordu; sayfa kodu
  (`hideStatusBarScrims`, görünüm başına bir kez) ScrimLight'ı göremiyordu. Commit `dea0c02c7` (PR dalına ikinci commit, force-push
  izni yok; çalışma dalında `1cee81312`): Shorts kapanınca alanlar asıllarına dönüyor, `PageAmbientColors.checkScrimsAgain` ile
  yeniden gizleniyor. Test APK yt-morphe run 46644981791 (#189).
- Test #189: ana sayfa üst kısmı (0-483 px, yeni üst sekmeler Home/Subs/Music/Live/More dahil) hâlâ 0x0f; log: Shorts kapanınca
  restore hiç olmamış (Shorts'un CTL'si başka örnek olabilir), yani sebep o değil. Tahmin: upstream `d6b976928` (sunucunun sayfa
  rengi kapatıldı) sonrası appbar arka planı `kbl` opak doluyor; `kbl` hep "kept" kalıyordu. Shorts: karanlık sahne (9:16) siyah
  bant sanılıp ışık videonun üstüne biniyordu. Ana sayfadan kanala ilk geçişte kısa renk geçişi: kullanıcı "kalabilir" dedi.
- **PR dalı tek commit `65a736f3a`** (kullanıcı izniyle force-push, upstream `dev` `3e9dc1f64`); çalışma dalında ayrı commit:
  appbar'ın düz renk olmayan arka planı `ToolbarLight` ile sarılıyor (ışık yalnızca dolu yerlere, log "Page ambient colors app bar
  background:"); Shorts bantları yalnızca alt ve üst eşitse (fark ≤ %25) ve iki örnekte aynı kalırsa. Test APK run 46654551155
  (#190). Testler bitmeden PR açılmayacak (kullanıcı kararı).
- **Kullanıcı onayladı (#190, 2026-12-01):** ana sayfa/sekmelerin üstü ve soğuk açılış ışıklı, Shorts iyi. Son temizlik (çalışmayan
  `findAvatar`, "too little color" ve appbar logları) PR dalında tek commit **`13c1e826d`** (upstream `dev` `3e9dc1f64`), çalışma dalında
  `691472bc2`. Derleme kontrolü için test APK run 46663350515 (#191). **PR'ı kullanıcı bir sonraki dev sürümü çıktıktan sonra açacak:**
  o zaman dal yeni upstream `dev`'e taşınıp (çakışma kontrolü) karşılaştırma bağlantısı yeniden verilecek.
- **Yeni tabana taşındı (2026-12-05, Morphe 2.5.0 çıktı):** #191 yeşildi. PR dalı tek commit **`476186b38`** (upstream `dev` `0e58dd41c`,
  v2.6.0-dev.1+34). Çakışmalar: `Settings.java` ve `strings.xml` upstream'de yeniden düzenlenmiş (satırlar yeniden eklendi), tema
  renkleri artık `PreferenceScreen.APPEARANCE`'ta (ayar orada, tema renklerinin üstünde). Upstream browse id kancasını yeniden yazdı
  (`browseIdInsertIndex` yok, kancalar `patch_showBrowseId` içinde index 2, v0 = browse id, p0 = fragment): `addBrowseFragmentHook`
  artık index 2'ye ekliyor (kendisinden önce eklenen browse id kancalarından önce çalışır). Test APK yt-morphe run 47552186594 (#200).
- **Karar (2026-12-05): iki PR, ayar tek (`morphe_interface_ambient_colors`).** Önce Shorts: dal **`feat/shorts-ambient-colors`**
  (`f6fd0f657`, tek commit, upstream `dev` `0e58dd41c`): `ShortsAmbientColors` (+ `initialize()`, ana activity onCreate'ten
  `MainActivityOnCreateFingerprint` ile; `checkScrimsAgain` çağrısı ve `isShortsLight` çıkarıldı, PR 2 geri ekleyecek), cam çubuk kancası,
  `themeColorLeadingPreferences`, açıklama yalnızca Shorts. Test APK yt-morphe run 47555918691 (#201), cihazda denenecek.
  PR 2 (sayfalar) sonra bunun üstüne kurulacak: `PageAmbientColors`'taki ShortsPlayerState gözlemcisi çıkarılacak.
- **Test #201 onaylandı. Kullanıcı kararı (2026-12-05): iki ayrı ayar.** PR 1 dal `feat/shorts-ambient-colors` tek commit **`708d680fc`**:
  `morphe_shorts_ambient_mode` ("Shorts ambient mode", Shorts oynatıcı ekranı, varsayılan kapalı), ThemePatch değişikliği yok.
  PR 2 dal `feat/interface-ambient-colors` = PR 1 + **`dadba0989`**: `morphe_interface_ambient_colors` yalnızca ana sayfa/kanal, Görünüm'de
  tema renklerinin üstünde (`themeColorLeadingPreferences`), Shorts gözlemcisi sayfa kodundan çıktı. Test APK #202 (run 47562736455,
  ikisini birden içeriyor). PR 1 karşılaştırma bağlantısı verildi (Tested on YouTube 21.47.483), PR'ı kullanıcı açacak. PR 2 bağlantısı
  PR 1 numarası belli olunca verilecek; PR 1 birleşince PR 2 tek commit'e indirilecek.
- **Test #202:** Shorts ve ayar yerleri onaylandı. Sayfalarda: hızlı yukarı kaydırınca ana sayfa üst çubuğu koyu bant, kanal başlığı
  (ad/avatar) bazen koyu, "Siz"de durum çubuğu bazen tema renginde/kaydırınca karışık. Sebep (APK 21.47.483): upstream `adf339284`
  (5 Aralık, rebase'le geldi) `45826171` (sayfa geçişi), `45850330` (kanal başlığı) ve tabs bar `45830993` bayraklarını false yapıyor;
  false iken `pta.aJ` üst çubuk kabına (`pta.t`) kalıcı tema rengi veriyor. PR 2 commit **`a5bfbaf4e`**: ThemePatch bu üç override'da
  `ThemePatch.useTransparentTopBar(Z)Z` çağırıyor (ayar açıkken YouTube'un değeri, kapalıyken false). Test APK run 47570222268 (#203).
  Kullanıcıya Shorts PR'ını açabileceği söylendi.
- Test #203: ana sayfa ve kanal onaylandı. "Siz" sekmesinde ayar açıkken durum çubuğu önce koyu, kaydırınca altı saydam (ayar
  kapalıyken YouTube'un gradyanı doğru). "Siz" ana sayfayla aynı fragment (`muw`), ışıksız. Commit **`61c0de972`**: bayraklar yalnızca
  ışıklı sayfada YouTube'un değeri (`PageAmbientColors.isShownPageLit()`: son browse id'nin sayfası, `navigatingAway` değil; arama
  sonuçlarında NONE), diğer sayfalarda false. Debug log "Transparent top bar:". Test APK run 47577855740 (#204).
- Test #204: ana sayfa/kanal tamam, "Siz" sürüyor; logda "Siz"de bayraklar false (ayar kapalıyla aynı), sebep bayrak değil. Bulunan:
  `hideStatusBarScrims` ana sayfada `MainCollapsingToolbarLayout.h` (durum çubuğu scrim'i, activity düzeyinde) alfasını 0 yapıp
  ışıksız sayfada geri vermiyordu. Commit **`59901a68b`** (PR 2 dalında ayrı, teşhis logu PR'dan önce çıkacak): gizlenen scrim'ler
  (`hiddenScrims`) ışıksız sayfada asıl alfalarına dönüyor; "Page ambient colors unlit top:" (1,5 ve 6 sn sonra durum çubuğu rengi,
  decor, `global_status_bar_view`, y=60'taki geniş arka planlar). Test APK run 47581713276 (#205).
- Test #205: "Siz" açılışta doğru; kaydırınca durum çubuğu saydam kalıyor. Log: scrim'ler hiç gizlenmemiş (renkleri alfa 0), asıl sebep
  `global_status_bar_view`: YouTube kaydırınca asıl ColorDrawable'ı ff0f0f0f yapıyor ama görünüm yeniden çizilmiyor, çünkü
  `setBackground(sarmalayıcı)` eski arka planın callback'ini null yapıyor (sarmalayıcı kendini callback yapmıştı). PR 2 tek commit
  **`a23a9fd01`**: `keepCallback` (PageLight, ColorLight, ToolbarLight `draw`'da asıl drawable'ın callback'i yeniden sarmalayıcı),
  scrim geri yükleme ve teşhis logları çıkarıldı. #206 derlenmedi (`keepCallback` parametresi `Drawable`, `Drawable.Callback`
  olmalıydı); tek commit **`055ef082d`**, test APK run 47591272935 (#207) yeşil. Shorts'taki `BarLight` aynı desende, onaylı olduğu
  için dokunulmadı.
- Test #207: "Siz" onaylandı. Abonelikler'den kanala gidip dönünce kanal çubuğu (Litho dolgusu, host `hfg`) koyu kalıyordu: kanal
  sayfasında dolgu asıl rengine dönüyor ama `lithoPending`'e girmiyordu. Commit **`d971db920`** (tek commit): sayfa dışındaki geniş
  dolgular bekletiliyor, bekleyenler yalnızca kendi sayfası gösterilince yeniden seçiliyor. Test APK run 47619864971 (#208) yeşil.
- Test #208: dönüşte sorun yok; kanala giderken bir an koyu (geçişte kanal sayfası güncel olunca abonelik dolgusu hemen asıl rengine
  dönüyordu). Commit **`91b447d39`** (tek commit): başka bir ışıklı sayfanın içindeki dolgu o sayfa görünürken saydam kalıyor
  (`isInsideOtherPage`). Test APK run 47622133905 (#209) yeşil.
- Test #209: Abonelikler'de kanal çubuğundan bir kanala (süzülmüş sayfa, "Visit channel") ve başka sayfalardan kanala geçerken
  ışık bir an kayboluyor (ekran görüntüsü: üst çubuk ışıklı, sayfa koyu). Log dosyası yüklemeye gelmedi. **PR 1 birleşti: upstream
  PR 5946** (`426d58daf`, bakımcı `ShortsAmbientColors`'ı düzenledi, Android 8 kontrolleri kaldırıldı: minSdk 26). PR 2 yeni upstream
  `dev` `0e58dd41c`→ güncel uca (`ac23f9aa4`) tek commit **`f8998a4b7`** olarak taşındı (çakışmalar: `Settings.java`,
  `ShortsAmbientColors.java`; `isAvailable()` çıkarıldı). Düzeltme: ışıklı bir sayfadan ışıklı sayfaya geçişte eski sayfa, yeni sayfa
  ışığıyla durana kadar (konumu iki karede aynı, en çok 600 ms) parlamaya devam ediyor (`handoverFragmentRef`); o sürede iki sayfa
  da kendi altına sayfa rengi çiziyor (ışıklar üst üste binmesin). Debug log "Page ambient colors handover from: / ended".
  Test APK yt-morphe run 47624409679 (#210). Karşılaştırma bağlantısı hazır (test onaylanınca kullanılacak).
- Test #210 (log): devir her geçişte hemen bitiyordu (yeni sayfa görünmeden iki karede aynı konumda çiziliyor), Abonelikler'in kanal
  çubuğu + çip satırı geçişte yine koyu. Commit **`74c783b40`** (tek commit): devir eski sayfa görünür kaldıkça sürüyor (100 ms'de bir
  `isShown`, en çok 1,5 sn). PR temizliği aynı commit'te: tüm debug loglar, hiç alan bulamayan `wrapAppBar`, fragment alanlarından
  görünüm arama ve yeniden denemeler (`onCreateView` kancası hep çalışıyor), FQN'ler, gereksiz importlar. Test APK run 47631032512 (#211).
- #211 derlenmedi: `wrapAppBar` silinirken bir `}` artık kaldı. #212 de derlenmedi: `makeOpaqueToolbar(view, null)` çağrısı
  eski parametreyle kalmıştı. Tek commit **`c4031cb42`**, test APK run 47632700126 (#213).
- Test #213: Abonelikler'den kanala geçişte kararma sürüyor (dokunur dokunmaz). Tahmin: dokununca kanal çubuğu yeniden çiziliyor,
  Litho rengi yeniden soruluyor; o an kanal sayfası güncel olduğu için `getLithoColor` Abonelikler dolgusunu opak yapıyordu
  (`isInsideOtherPage` yalnızca `updateLithoDrawables`'taydı). Tek commit **`dff9c5677`**: `getLithoColor`'da da başka ışıklı,
  görünür sayfanın geniş dolgusu saydam. Test APK run 47634964606 (#214). Kullanıcı: düzelmezse böyle gönderilecek.
- Test #214: tam düzelmedi, kullanıcı kararı PR açılacak. Upstream v2.6.0-dev.2 (`2099c8efd`) çıktı, dal çakışmasız taşındı: tek commit
  **`bf97211e8`**; gereksiz kod taraması temiz (debug log, kullanılmayan alan/metot/import yok; javac kontrolü temiz). Test APK run
  47648453477 (#215). Karşılaştırma bağlantısı verildi (açıklamada bilinen sorun olarak Abonelikler kanal çubuğundan geçişte kısa
  kararma), PR'ı kullanıcı açacak.
- **PR açıldı (2026-12-06): upstream PR 5968** (dal `feat/interface-ambient-colors`, `bf97211e8`), bakımcı incelemesi bekleniyor.
  Dala bakımcı push ederse yerel commit'ten önce `origin`'den çekilir.
- **Bakımcı dalı düzenledi (2026-12-06):** bizim commit yeni `dev`'e taşındı (`a3200bbbe`) + `5e5f24ed3` "refactor: Simplify
  Interface ambient colors" (ayar Ambient mode ekranında, ThemePatch tercih düzeni geri alındı, yeniden başlatma gerekiyor,
  kancalar `addBrowsePageHook`/`addBrowseViewHook(page, view)`, satır içi önizleme videosunun üstüne ışık çizilmiyor).
  Dersler kalıcı notlarda. Fork'a yanlışlıkla açılmış PR (`feat/interface-ambient-colors` → fork `main`, ilgisiz
  "VideoInformation" başlığı) birleştirilmeden kapatıldı. Bakımcının hâliyle test APK yt-morphe run 47674782379 (#216).
  Dala bizden push yok (temizliği bakımcı yaptı); test sorun gösterirse ayrı küçük commit, önce `origin`'den çekilerek.

### 2026-11-28: Shorts sağ kenarına Temiz ekran ve İndir düğmeleri

- **İstek:** Shorts menüsündeki "Temiz ekran" ve İndir, sağdaki eylem düğmelerinin üstünde düğme olsun.
- **APK (21.47.483):** "Temiz ekran" YouTube'un clear mode'u, metni sunucudan geliyor. Menü komutu
  `ReelWatchFragment.ad(state)` çağırıyor (`$ReelSequenceControllerStateKey` sınıfı); denetleyici
  `shorts_clear_mode_global_key`, durum enum'u `REEL_CONTENT_CLEAR_MODE_STATE_ACTIVE`. Çıkış düğmesi
  `reel_clear_mode_exit_button` (YouTube'un kendi düğmesi).
- **Commit `0515ff062`** (dal `ccr-57f7d188-r8lymm`, upstream `dev` `13e64613f` / v2.5.0-dev.3 üzerinde): yeni yama
  "Shorts action buttons", ayarlar `morphe_shorts_clear_screen_button` ve `morphe_shorts_download_action_button`
  (Shorts ekranı, varsayılan açık). Fragment'a `patch_enterClearScreen` eklenip `ad(ACTIVE)` çağrılıyor, fragment
  `r_fs` metodundan alınıyor. Düğmeler `reel_player_overlay_container` üstünde yerel görünüm; en üstteki eylem düğmesi
  geometriden bulunuyor (sağ kenar, dar, en az 3 tane), onun üstüne yerleşip görünürlüğünü/alfasını izliyor.
  Clear mode bulunamazsa (eski sürüm) yalnızca indirme düğmesi. Debug log: "Shorts top action button:",
  "Shorts action buttons not found", "Turning on the clear screen".
- Test APK yt-morphe run 46198619949 (#164, Amoled, `morphe=RAMiK4/morphe-patches@ccr-57f7d188-r8lymm`); yerelde
  derlenmedi, derleme hatası olursa o çalıştırmada görünür. Cihaz denemesi bekleniyor.
- Test #164: kullanıcı iki düğmeyi de onayladı. İstekler: düğmeler en altta Ses düğmesinin üstünde olsun
  (Paylaş, Remix, İndir, Temiz, Ses); etiketsiz eylem düğmeleri (beğeni ve yorum sayısı kalsın).
- **Commit `37cf5e596`:** sütun Ses düğmesi ile üstündeki düğme arasına giriyor, diğer düğmeler sütun yüksekliği kadar
  `translationY` ile yukarı kayıyor (uygulama değiştirirse yeniden; gizlenince geri alınıyor). En alttaki bulunan düğme
  Ses sayılıyor (Ses düğmesi olmayan Shorts'ta sütun son düğmenin üstüne girer). Yeni ayar
  `morphe_shorts_hide_action_button_labels` (varsayılan kapalı, yeniden başlatma): `hookLithoSpannableString` ile yolu
  `shorts_action_bar.e`/`reel_action_bar.e` olan rakamsız metinler boşaltılıyor; bizim düğmelerin etiketi de yok.
  Debug log: "Shorts action buttons: N ...", "Hiding Shorts action button label:". Test APK yt-morphe run 46201071088 (#165).
- Test #165: etiket gizleme çalışıyor (yol `reel_action_bar.eml|...|reel_action_button.eml|...|TextType`). Sorun: tek tek
  yukarı kaydırılan beğeni/yorum kabın sınırı dışında kırpılıyor (düğmeler 224x210 px, beğeni y=1169).
  İstekler: İndir üstte, Temiz altta; etiket "Temiz" (İngilizce kaynak "Clear", TR Crowdin'den); ayarlar Shorts oynatıcı ekranında.
- **Commit `3974a71ab`:** düğmelerin ortak dar ebeveyninin `setTop`'u sütun yüksekliği kadar yukarı alınıyor (düğmeler
  sınır içinde kalıyor, dokunma çalışıyor), Ses düğmesinin ebeveyn altındaki çocuğu `translationY` ile geri iniyor;
  her taramada (250 ms) önce geri alınıp ölçülüyor. Dar ebeveyn yoksa sütun en üstteki düğmenin üstüne. Ayarlar
  `addShortsPlayerPreferences`. Debug log: "Shorts action buttons container:". Test APK run 46204087604 (#166).
- Test #166: hâlâ kesik. Log: kap `ComponentHost` 224x1274 y=1169, ebeveyni Litho görünümü `hfg` 1260x1274 da
  y=1169'dan başlıyor, yani yukarı taşan her şeyi o kırpıyor (kanal adı/başlık da onda; oynatmak riskli). Kullanıcının
  önerisiyle düğmeler Beğeni'nin üstünde. Ayarlar Shorts oynatıcı ekranında (onaylandı).
- **Commit `1f97f9679`:** sütun en üstteki düğmenin üstünde (İndir, Temiz, Beğeni, ...). Etiketsiz modda düğmelerin kap
  altındaki çocukları Ses düğmesine doğru aşağı (kırpılmayan yön) `translationY` ile eşit aralıkla (50 dp) sıkışıyor,
  bizim hücreler de 50 dp. Test APK run 46206182986 (#167).
- #167 derlenmedi (iki denemede de): `Column.labelessPitch` alanı bildirilmemişti. Commit `b9533614f` alanı ekliyor.
  Test APK run 46206915769 (#168).
- Test #168: çalışıyor. İstek: düğmeler sağ üstte "⋯" menüsünün altında, sıra Temiz, İndir; duraklatınca çıkan üst sekmeleri
  (Abonelikler, Canlı, Trendler) gizleme seçeneği. Sekmeler sunucudan geliyor (APK'da yok); mevcut "Duraklama katmanı
  düğmelerini gizle" (`shorts_paused_state`, `lens_paused_state`) muhtemelen kapsıyor, kullanıcı deneyecek, yeni ayar eklenmedi.
- **Commit `11def3731`:** pencerede sağ üstteki en üst küçük tıklanabilir görünüm (üst %20, sağ kenara 40 dp, 24-80 dp)
  "⋯" sayılıyor; sütun onun altında, altındaki geniş satırlar (sekmeler, genişliğin %60'ı, ≤80 dp) görünürken onların
  altında. Bulunamazsa eski yer (Beğeni'nin üstü). Debug log: "Shorts header button: ... row: ...". Test APK run 46228570159 (#169).
- **Kullanıcı onayladı (2026-11-29):** düğmeler doğru yerde; "Duraklama katmanı düğmelerini gizle" üst sekmeleri de gizliyor.
  Temizlik (tanı logları çıktı, açıklamalar yeni yere göre), etiket gizleme varsayılan açık. İki ayrı PR (karar: varsayılan
  değişikliği yeni yamayı bekletmesin): **`feat/shorts-action-buttons`** (`a8109a713`, tek commit) ve
  **`fix/shorts-paused-overlay-default`** (`3a1cd00bc`, `morphe_hide_shorts_paused_overlay_buttons` varsayılan açık), ikisi de
  upstream `dev` `80f568941` üzerinde. PR dalı test derlemesi #170 başlatıldı. Karşılaştırma bağlantıları verildi, PR'ları kullanıcı açacak.
  Çalışma dalı `ccr-57f7d188-r8lymm` geçmiş olarak duruyor.
- **Kullanıcı kararı (2026-11-29): tek PR.** Varsayılan değişikliği `feat/shorts-action-buttons`'a ikinci commit olarak
  eklendi (`22844e1f8`, force-push yok), açıklamada bir paragrafla belirtildi. `fix/shorts-paused-overlay-default` gereksiz.
- Kullanıcı force-push izni verdi: dal tek commit **`a7e0dbbf3`** (upstream `dev` `80f568941` üzerinde). Bağlantı aynı.

### 2026-11-25: Glass menus pil tasarrufu, açılış geçişi, bildirimler menüsü

- **Test ortamı (kullanıcı kararı, 2026-11-25):** Morphe yama testleri artık **Amoled `app.morphe.android.youtube`**
  varyantında; RLX testleri Original BBK'da kalıyor. `RAMiK4/yt-morphe` `release.yml`'e `morphe` girdisi eklendi
  (yt-morphe PR 44-47, birleşti): `morphe=RAMiK4/morphe-patches@<dal>`, `publish` kapalı; seçenek dosyası verilmeden
  Morphe'nin varsayılan yamaları (Manager gibi), ek/extras yok, yalnızca Amoled. `rlx` girdisi bu modda kullanılmıyor. Fork'ta Actions hâlâ kapalı (derleme kontrolü çalışmıyor).
- **Dal `claude/morphe-patches-glass-blur-95z7ct`** (`afc5360a3`, upstream `dev` `e09ea081d` üzerinde):
  pil tasarrufunda sistem pencere bulanıklığını kapatıyor (menü %92 opak oluyordu); Android 14+'da menü arkadaki
  activity penceresini kendisi bulanıklaştırıyor (`GlassMenusPatch.Backdrop`, RenderNode + RenderEffect, karartma
  dahil; video/diğer pencereler girmez). Açılış geçişi için bulanıklık durumu bağlanırken `isCrossWindowBlurEnabled()`
  ile hemen alınıyor (dinleyici ilk kareden sonra geliyordu). Debug log: "Glass menu blurs the app itself:".
- **Bildirimler menüsü satırları (upstream issue 5179):** upstream `dev`'de zaten düzeltilmiş (`5007bbc63`, dev.11'den
  sonra, henüz sürümde değil); test derlemesine giriyor. Music mini oynatıcı kapak (issue 4799) upstream 5117 ile düzeldi.
- Test APK #157 (run 45579155500): kullanıcı onayladı (pil tasarrufunda cam, açılış geçişi yok, Bildirimler satırları cam).
- **Commit `098eec7f2`:** indirmedeki "Lütfen bekleyin" YouTube'un doğrudan gösterdiği `ProgressDialog`
  (`offline_stream_selection_waiting`, iki metot; DialogFragment değil, kanca ulaşmıyordu):
  `DownloadProgressDialogFingerprint.matchAll()` + `onProgressDialogShown` (pencere arka planı her opak renk olabilir,
  köşe ondan). Log (RLX, öncesi): içerik değişirken panel bir kare boş kalıp cam tüm sheet'e yayılıyordu
  (insets 0,0,0,0); panel boşken eski konum korunuyor. Test APK #158 (run 45595209289), cihaz denemesi bekleniyor.
- **Varsayılan ayarlar:** Amoled'de RLX kodu yok; RLX `rlx/defaults.json`'dan Morphe'de olanlar (126, saf siyah/beyaz,
  RLX logo/ad/renk ve Yandex VOT hariç) yt-morphe `morphe-test/settings.json` (PR 48), kullanıcı içe aktaracak.
- Test #158: "Lütfen bekleyin" kısmen cam (tema arka planları siyah kalmıştı). Commit `8193fed11`: progress dialog'da
  içerideki ve içerik ile decor arasındaki tüm opak dolgular gizleniyor (`hideAllFills`); ayarın "pil tasarrufu" onay
  penceresi kaldırıldı (Android 14+'da artık doğru değil). Test APK #159 (run 45611154919), cihazda denenmedi.
- **Upstream PR dalı `fix/glass-menus-battery-saver`** (`2a62a1add`, tek commit, upstream `dev` `8822fdf13` üzerinde).
  Karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak.

### 2026-11-21: Glass menus (upstream PR 5107) alttaki menülerde üstte fazla boşluk

- **Sorun (kullanıcı ekran görüntüleri):** cam, `design_bottom_sheet`'in tamamına çiziliyor; asıl panel onun içinde
  üstte ve yanlarda boşluklu bir dolgu. Camlı menü panelden ~40dp yukarıda başlıyor, yanlarda kenara dayanıyor.
- **Commit `8cddcf096`** (dal `fix/glass-menus-sheet-panel`, PR dalı `feat/glass-menus` `2f8031373` üzerinde; PR dalına
  bakımcı da push ediyor, ona dokunulmadı): yalnızca bottom sheet'te gizlenen menü rengindeki dolguların birleşimi
  panel sayılıyor, cam ve bulanıklık `LayerDrawable` iç boşluklarıyla oraya çiziliyor, outline `tint`'ten, köşe yarıçapı
  en büyük dolgudan. Debug logda "Glass menu panel insets:".
- PR 5107 upstream `dev`'de birleşmiş (`ed52a0dda`). Upstream fix dalı **`fix/glass-menus-sheet-gap`** (`a73d2145b`,
  tek commit, upstream `dev` `ac44b74ff` / v2.4.0-dev.7 üzerinde); `fix/glass-menus-sheet-panel` gereksiz.
- **Test (kullanıcı kararı):** RLX üzerinden. `RAMiK4/yt-morphe` `release.yml` artık yalnızca `rlx` (Ramik4/rlx-patches
  dal/etiket) ve `publish` alıyor; fork'ta Actions kapalı. RLX'in Glass menus kodu ayrı (`app.rlx...glassmenus.GlassMenus`,
  `LithoDrawables`), düzeltme uyarlandı: rlx-patches dal `fix/glass-menus-sheet-gap` (`a897fde`), **rlx PR 20**
  Test APK yt-morphe run 44930971486 (#145).
- **Kullanıcı onayladı (2026-11-21).** rlx PR 20 `main`'e birleştirildi (squash `6b813a6`). Upstream için karşılaştırma
  bağlantısı verildi (dal `fix/glass-menus-sheet-gap`), PR'ı kullanıcı açacak.
- **Upstream PR 5128 açıldı.** Çakışma: upstream "YouTube Music Glass menus" (5123) kodu
  `extensions/shared-youtube/.../shared/patches/glassmenus`'a taşıdı. Upstream `dev` dala merge edildi (force-push yok,
  git yeniden adlandırmayı kendisi çözdü), değişiklik yeni dosyada; artık Music'in alttaki menülerini de etkiliyor.
- **Music testi ve yorum kutusunda titreme (2026-11-21):** yorum yazarken cam her harfte opak olup geri geliyor.
  Tahmin: Litho her harfte yeni dolgu bağlıyor, dolgular yalnızca 150 ms'de bir taranıyordu. Düzeltme (henüz Morphe
  dalında değil): `LithoFills.changes()` sayacı ve `OnGlobalLayoutListener`; yeni dolgu ya da yerleşim olunca aynı
  karede taranıyor. Test için rlx-patches dal **`test/music-glass-menus`** (`main`'e girmez): RLX'in kendi YouTube Glass
  menus'u silindi, Morphe 5107 + 5123 + 5128 + titreme düzeltmesi uygulandı (RLX Morphe dev.6'da, sığ klonda merge 166
  çakışma verdi). Test APK'ları: yt-music-morphe run 44937607673 (#35), yt-morphe run 44937610296 (#146);
  derleme rlx Build run 44937605077. Onaylanırsa titreme düzeltmesi upstream için ayrı dal olacak.
- **Kullanıcı onayladı (2026-11-21):** YouTube'da titreme yok, Music'te Glass menus sorunsuz. Upstream titreme dalı
  **`fix/glass-menus-litho-flicker`** (`cd16dac28`, tek commit, upstream `dev` `d214a06f2` üzerinde; 5128 ile birlikte
  çakışmasız). Karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak. RLX'in kendi kodu için yalnızca yerleşim
  dinleyicili uyarlama: rlx dal `fix/glass-menus-flicker` (`8d30b36a`), **rlx PR 21** (cihazda denenmedi, onaysız
  birleştirilmez), test APK yt-morphe run 44940099606 (#147). `test/music-glass-menus` yalnızca testti, gereksiz.
- **Başlıklar (2026-11-21):** iki PR'ın başlığı `fix(YouTube & YouTube Music - Glass menus): ...` olarak verildi
  (5128'i kullanıcı düzenliyor). Upstream tarafı kullanıcıda.
- **rlx PR 21 birleştirildi (2026-11-21, squash `f232b3b`):** kullanıcı cihazda denemeden birleştirmeyi istedi (derleme
  ve test APK #147 yeşil). RLX hâlâ kendi Glass menus'unu taşıyor; Morphe dev.7+ ile eşitlenirken Morphe'nin Glass
  menus'u (YouTube + Music) gelecek, iki yama çakışacak: o zaman RLX'inki kaldırılıp Morphe'ninki kullanılmalı
  (`test/music-glass-menus` bu birleşimin denenmiş hâli; RLX'in TR metinleri Crowdin'den gelmeyene kadar eksik kalır).

### 2026-11-18: Cam navigasyon çubuğu alt boşluk ve kenar çizgisi ayarları

- **İstek (kullanıcıların özellik istekleri):** kapsül ile sistem gezinme alanı arasına ayarlanabilir alt boşluk
  (iOS gibi yüzen çubuk); kapsülün beyaz kenar çizgisini kapatma ayarı. Aşağı kaydırınca gizlenme zaten YouTube'un
  kendi davranışı (20.31+), "Disable auto-hide navigation bar" açıksa gizlenmez: kod değişikliği yok.
- **Commit `e1cc84cc0`** (dal `feat/glass-bar-margin-edge`, upstream `dev` `f0014c44e` üzerinde): yeni ayarlar
  `morphe_navigation_bar_glass_edge` (varsayılan açık; kapalıyken `GlassCapsuleDrawable` rimScale 0, önizleme dahil)
  ve `morphe_navigation_bar_glass_bottom_margin` (0-48 dp, adım 2, varsayılan 0). Boşluk
  `YouTubeGlassNavigationBar.getFloatingRoom`'da odaya ekleniyor; padding birden çok yerden yeniden verildiği için
  son üretilen odalar tutuluyor, aynı değer gelince tekrar eklenmiyor. Kapsülün odaya uzanması boşluk kadar azaltıldı.
  Kullanıcı test APK ile ikisini de onayladı. Karşılaştırma bağlantısı verildi (upstream issue 4796 ve 4843'ü kapatıyor),
  **PR açıldı: upstream PR 4975**.
- **Hata (kullanıcı, 2026-11-18):** boşluk açıkken 3 tuşlu gezinmede ve görünür jest çubuğunda kapsül aşağıya,
  sistem alanına uzuyor. Log: çubuğun alanındaki oda (147/63) uygulamanın yüksekliğine ekleniyor, padding ise boşlukla
  (231) veya ön çizimde `getFloatingRoom(0)` ile 203 oluyor; `getAppRoom` padding'e göre "görülen oda"yı bulamayıp 0
  dönüyor, padding'in tamamı yüksekliğe ikinci kez ekleniyor. İlk padding çubuğun yüksekliği 0 iken ham geliyor
  (`isHorizontalBottomBar` false). Commit `aef4c1fd3`: boşluk açıkken `getAppRoom` uygulamanın alanını
  (`patch_getSystemButtonsRoom`) kullanıyor; ön çizimde ham padding'e boşluk ekleniyor (`getFloatingRoom(room)`).
  Test APK (yt-morphe, `official_only`) ve derleme kontrolü başlatıldı, kullanıcı denemesi bekleniyor.
  İşe yaramadı: loglarda alan hep 0 (yükseklik 462 = 168 + 147 + 147). Commit `9e3be1311`: uygulamanın odası
  ölçülen yükseklikten (`height - baseHeight`) tanınıyor, padding'e eşitse veya `max(oda, 10dp) + boşluk`'a eşitse
  (`isAppRoom`); boşluk açıkken `getAppRoom` görülen odayı döndürüyor. Yeni test APK ve derleme kontrolü başlatıldı.
- **Kullanıcı onayladı (2026-11-18).** PR 4975 bu arada upstream'de birleşmişti (`96b7181d8`), düzeltme ayrı PR:
  dal **`fix/glass-bar-bottom-margin-room`** (`a5e186eb9`, tek commit, upstream `dev` `7014677db` / v2.4.0-dev.2 üzerinde,
  dosya test edilen sürümle aynı). Derleme kontrolü başlatıldı, karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak.

### 2026-11-18: Gönderi çevirisi metni orijinalden küçük

- **Sebep (tahmin, koddan):** `PostTranslatePatch.createTranslationText` yalnızca tüm metni kaplayan span'ları
  kopyalıyor; bağlantılı/çok parçalı metinlerde boyut her parçanın span'ında, paint'te değil. Çeviri paint'in küçük
  boyutuyla çiziliyor. Kullanıcı "+2px" istedi; sabit büyütme yerine orijinalin boyutu kullanılıyor.
- **Commit `9025fa02c`** (dal `fix/post-translate-text-size`, upstream `dev` `f0014c44e` üzerinde): rengin yanında
  ilk harfin boyut/yazı tipi span'ları (`MetricAffectingSpan`) da kopyalanıyor. Debug logda "Translation text spans:".
  Kullanıcı test APK ile onayladı (çeviri orijinalle aynı boyutta). **PR açıldı: upstream PR 4972**.

### 2026-11-18: Akış önizlemesinde rozetler ve Daha sonra izle düğmesi kalsın

- **İstek:** akışta önizleme oynarken izlenme ve beğeni rozetleri ile Daha sonra izle düğmesi görünmüyor; kalmalı.
- **Sebep:** üçü de `FeedVideoCardsPatch.isCardPlayingInline` iken bilinçli gizleniyordu. Satır içi oynatıcı listenin
  altında, kart onu küçük resimden gösteriyor (`FeedCardLayoutPatch` yorumu), yani kart overlay'i oynatıcının üstünde.
- **Commit `047e9dcd0`** (dal `feat/feed-badges-inline-preview`, upstream `dev` `f0014c44e` üzerinde): rozetler
  önizlemede yerinde kalıyor; düğmeler (Daha sonra izle, sıra) oynatıcının sağ üstteki sessiz düğmesinden kaçmak için
  sol üst köşeye, beğeni sayıları sol üstteyse (`FeedEngagementCountsPatch.isAtTopLeft`) sessiz düğmesinin altına
  iniyor; dokunma da önizlemede çalışıyor. Kullanıcı test APK ile onayladı (sol üstte düğme, sağda ses + CC).
  Commit `18a25ffef`: "Top left vertical" modunda düğmeler ses düğmesinin altına değil (CC'ye çarpıyordu) ses/CC
  sütununun soluna. Beğeni oranı ayarı zaten varsayılan kapalı. Force-push izni yok, dalda 2 commit. PR karşılaştırma
  bağlantısı verildi. **PR açıldı: upstream PR 4973**.

### 2026-11-18: Gizli modda navigasyon çubuğu yok, cam çubuk açık (upstream issue 4907)

- **Bildirim:** cam çubuk açıkken gizli modda (incognito) navigasyon çubuğu görünmüyor (GmsCore); root'lu sürümde
  az görünüyor, normal moda dönünce de YouTube yeniden başlatılana kadar bozuk kalıyor.
- **APK (21.45.82, androguard):** `bottom_bar_container`, "bottom_bar_refactor" düzenlerinde FrameLayout, diğerlerinde
  LinearLayout. `slim_status_bar` (gravity bottom) `Lawhp` ile `addView` ediliyor, kapta LayoutTransition var.
  `Lkhn.e()` çubuğa `bottomMargin = gizli mod çubuğu yüksekliği × görünme oranı`, yükseklik `(1-h)×(b+d)`, alt boşluk
  `d` (sistem çubuğu), translationY veriyor; gizli mod çubuğuna alt boşluk `d` ve translationY `d - f×d`. Bizim
  `setSlimStatusBarRoom` (eski LinearLayout düzenine göre) aynı boşlukları ikinci kez değiştiriyor: şüpheli.
- **Dal `fix/glass-bar-incognito`** (`83e170f67`, upstream `dev` `f0014c44e` üzerinde): yalnızca teşhis, debug logda
  "Slim status bar layout:" satırı (kap türü, iki çubuğun konum/yükseklik/margin/padding/translation değerleri).
  Test APK (yt-morphe, `official_only`) ve derleme kontrolü başlatıldı. Kullanıcı gizli moda girip çıkarak log alacak.
- **Log (kullanıcı, jest çubuğu gizli, sistem boşluğu 0):** FrameLayout kap; gizli mod açılınca çubuk 203→168 (yüzer
  35 px kayboluyor), sonra üst boşluk kare kare 0→132'ye çıkıyor (tuş içeriği kapsülden taşıyor). Sebep:
  `watchSlimStatusBar` oda 0 iken de `setAppRoom(35)` ve `patch_setSystemButtonsRoom(35)` yapıyor; yüzer boşluk
  "uygulamanın eklediği" sayılıp `getAddedRoom` 0 dönüyor, uygulama yeniden başlayana kadar kalıyor.
- **Commit `73bfd2d4d`:** oda 0 ise taşıma yapılmıyor (`if (room <= 0) return;`). Test APK ve derleme kontrolü başlatıldı.
  Düzelirse PR için teşhis log commit'i çıkarılıp tek commit'e indirilecek.
- **Kullanıcı onayladı (2026-11-18):** gizli moda girip çıkınca cam çubuk sorunsuz. PR dalı **`fix/glass-bar-incognito-room`**
  (`213f6819d`, tek commit, teşhis logu yok, upstream `dev` `f0014c44e` üzerinde); `fix/glass-bar-incognito` çalışma
  dalı. Karşılaştırma bağlantısı verildi. **PR açıldı: upstream PR 4971**.

### 2026-11-15: YouTube cam navigasyon çubuğu bulanık değil (upstream issue 4831)

- **Bildirim:** YouTube **21.46.520 Beta** (desteklenen en yeni 21.45.82), log yok, HyperOS ekran görüntüsü: kapsülün
  içi koyu ve opak, arkadaki sayfa görünmüyor (kapsülün dışında görünüyor); opaklık %50, yuvarlak çubuk açık.
- **Koddan:** YouTube çubuğu kendi bulanıklığını çizmiyor, uygulamanın translucent navigasyon çubuğu bulanık arka
  planını kapsüle kırpıyor (`setAppBackground`); bulanıklık yalnızca Android 14+ ve donanım hızlandırmalı
  (`NavigationBarPatch.useNavigationBarBlur`), Navigation bar style Transparent/Opaque'ta yok. Android 12/13'te
  bilinçli kapalı (oynatıcı sürüklenirken çökme).
- **Durum:** kod değişikliği yok; issue sahibinden Android sürümü, Navigation bar style ve debug log istenecek
  ("Glass navigation bar", "translucent background", "blur tint alpha" satırları). 21.45.82 ile de denemesi istenecek.

### 2026-11-15: YT Music 9.30.53'te cam navigasyon çubuğu ve mini oynatıcı bozuk (upstream issue 4799)

- **Bildirim:** YT Music 9.30.53; issue'da yalnızca ekran görüntüleri (proxy'de 403) ve 3 yorum (okunamadı). Kullanıcının
  ilettiği debug logda çubuk uygulanıyor (yükseklik 184, sistem boşluğu 46, kapsül 143), hata yok.
- **Sebep (koddan):** cam çubuk ve mini oynatıcı uygulamanın floating miniplayer'ına göre yerleşiyor; yama onu
  (`FloatingMiniplayerFeatureFlagFingerprint`, bayrak 45823962) ve yan boşluğunu yalnızca 9.39+'da açıyor. 9.30.53'te
  mini oynatıcı tam genişlik/yerleşik kalıyor. 9.30.53 APK'sı elde yok, bayrağın orada olup olmadığı doğrulanmadı.
- **Commit `2b23a8890`** (dal `fix/music-glass-bar`, upstream `dev` `57b14fca2` üzerinde): 9.39 öncesinde cam
  ayarları eklenmiyor, `MusicGlassNavigationBar.isGlassSupported()` yalnızca 9.39+'da `true` döndürülüyor (önceden
  kaydedilmiş ayar kullanılmıyor; `ChangeMiniplayerColorPatch` da bu kontrolü kullanıyor). Derleme kontrolü başlatıldı.
  Kullanıcıya issue ekran görüntülerinde ne göründüğü soruldu.
- **Ekran görüntüleri (issue sahibi, Android 13, 2.3.0-dev.3):** her iki opaklık %0. Cam çubuk düzgün görünüyor;
  mini oynatıcı kartı yanlardan içeride ama **kapak resmi yok** (sol taraf boş) ve kart opak (Android 13'te bulanıklık
  yok, sayfa rengiyle dolduruluyor: tasarım gereği). Tahmin: 9.30'da kapak mini oynatıcının altında çiziliyor, kart
  örtüyor (doğrulanmadı). Commit `9cb462437`: kısıtlama yalnızca cam mini oynatıcıda
  (`isMiniplayerGlassSupported`), cam çubuk her sürümde açık. Derleme kontrolü run 43701442271 (ilk commit) yeşil,
  ikinci commit için yeniden başlatıldı. Issue sahibine sorulacak: cam mini oynatıcı kapalıyken kapak görünüyor mu,
  9.45/9.46'da sorun sürüyor mu.

### 2026-11-15: Gönderilerde indirme düğmesi yok, Morphe dili YouTube dilinden farklı (upstream issue 4660)

- **Sebep (issue sahibinin debug logu):** öğeler kaydediliyor ("Post element ... with N images"), ama
  `Share button labels: [Share]`: Morphe dili İngilizce, cihaz/YouTube dili Hindi (`hi_IN`). Share düğmesinin
  açıklaması sunucudan YouTube dilinde geliyor, yama yalnızca Morphe dilindeki etiketlerle arıyordu; düğme bulunmayınca
  indirme düğmesi çizilmiyor. Seyrek olması bundan (iki dilin farklı olması gerekiyor).
- **Commit `22e3ec674`** (dal `fix/post-image-download-language`, upstream `dev` `8c40810e7` üzerinde): etiketler
  Morphe dili, YouTube görünümlerinin dili, `Locale.getDefault()` ve cihaz dillerinde okunuyor
  (`ResourceUtils.getStringByLocale` / `getSystemStringByLocale`), diller değişince yenileniyor. Debug logda dillerle
  birlikte yazılıyor. Derleme kontrolü run 43697474115 yeşil.
- **Test:** kullanıcı dilleri farklı yapınca sorunu kendinde de gördü. Test APK yt-morphe run 43698407768 (#120,
  `official_only`) işe yaramadı: log `Share button labels: [Поделиться] languages: [tr_TR]` (YouTube Türkçe, Morphe
  Rusça); `ResourceUtils.getStringByLocale` Morphe dilini döndürüyor. Commit `0d84bd20d`: etiketler görünümün
  context'inden `createConfigurationContext` ile her dilde okunuyor. Test APK run 43699419411 (#121): kullanıcı
  onayladı. Force-push izni olmadığından tek commit yeni dalda: **`fix/post-image-share-label`** (`26618e3a0`, upstream
  `dev` `a04b05c6c` üzerinde); `fix/post-image-download-language` geçmiş olarak duruyor. Karşılaştırma bağlantısı
  verildi, PR'ı kullanıcı açacak.

### 2026-11-15: Canlı yayından sonra Shorts menüsünde Hız yok (upstream issue 4759)

- **Gerçek sebep (issue sahibinin debug logu):** canlı yayının sohbet paneli `live-chat-item-section` iki kez açılıp
  (`EngagementPanel.open`) bir kez kapanıyor; kuyrukta bir kopyası kalıyor. `FlyoutUtils.isShortsPlayerMenu`
  `EngagementPanel.getLastOpenedPanelId() != null` ise menüyü panel içi menü sayıyor, Shorts eklerini (Hız) koymuyor.
  Yeniden başlatınca kuyruk boşalıyor. Logda Shorts'ta `isLiveStream` doğru şekilde false: ilk iki deneme yanlış izdi.
- **Dal `fix/shorts-speed-live-chat`** (`b779a5086`, tek commit, upstream `dev` `197969bc9` üzerinde):
  `EngagementPanel.open` aynı paneli kuyruktan çıkarıp sona ekliyor. Build pull request #156 (run 43743477562),
  test APK yt-morphe #122 (run 43743480681).
- **Kullanıcının logu (2026-11-15):** sorun onda da var. Sohbet iki kez açılıyor, canlı yayın mini oynatıcıya alınıp
  Shorts açılınca kapanış hiç kaydedilmiyor: yalnızca tekilleştirme yetmez. Commit `6f5fa8f2c`: `EngagementPanel` panelleri
  Shorts oynatıcısında açılıp açılmadığıyla tutuyor, yeni `getLastOpenedShortsPanelId()`; `FlyoutUtils.isShortsPlayerMenu`
  ve `ShortsAutoplayPatch` (panel açıkken Short ilerlemiyordu) onu kullanıyor. Build pull request #157 (run 43749276592),
  test APK #123 (run 43749279545). Kullanıcı onayladı ("sorun çözüldü").
- **PR dalı `fix/shorts-live-chat-panel`** (`7c346d5fc`, tek commit, upstream `dev` `b33b2f7e7` üzerinde); çalışma dalları
  `fix/shorts-speed-live-chat` ve `fix/shorts-speed-after-live` gereksiz. Karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak.
- Eski dal `fix/shorts-speed-after-live` (canlı yayın durumu denemeleri, #149/#150) gereksiz.
- Kullanıcıda sorun oluşmuyor; Shorts varsayılan hızı da canlı yayından sonra korunuyor.

### 2026-11-15: YT Music Beğenilenler'de Oynat düğmesi cam çubuğun altında (upstream issue 4693)

- **Sebep (9.45.51 APK, androguard):** Beğenilenler sayfası düzeninde (CoordinatorLayout, çökebilir başlık) "Oynat"
  düğmesi `extended_floating_action_button` (ExtendedFloatingActionButton, kaydırınca yuvarlak); `MusicGlassNavigationBar`
  yalnızca `floating_action_button`'a alt boşluk ekliyordu.
- **Commit `488dd84c5`** (dal `fix/music-liked-play-button`, upstream `dev` `232f6d076` üzerinde): iki id de aynı alt
  kenar boşluğunu alıyor. Derleme kontrolü ve YT Music test APK (yt-music-morphe run 43670937998, #27; bu depoda
  `official_only` yok, ekler giriyor) yeşil; kullanıcı onayladı ("sorun düzeldi"). Dal zaten tek commit ve upstream `dev` ucunda,
  karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak.

### 2026-11-15: Kart düzeninde Daha sonra izle düğmesi kenara taşıyor (upstream issue 4802)

- **Durum:** test APK #117 ile kullanıcı onayladı ("sorun düzeldi"). PR dalı **`fix/feed-watch-later-button-card`**
  (`fd3ac21de`, tek commit, upstream `dev` `e0c196358` üzerinde, debug log ve süre yazısından boşluk hesaplayan ilk
  deneme çıkarıldı); çalışma dalı `fix/feed-watch-later-card-offset` geçmiş olarak duruyor. Karşılaştırma bağlantısı
  verildi. **PR açıldı: upstream PR 4854**, bakımcı incelemesi bekleniyor.
- **Sorun:** "Feed card layout" kartlarında küçük resim kartın içinde, düğme ise host'un sağ kenarına göre (8dp)
  konuyordu; süre rozetinden sağda ve üstte kalıyordu.
- **Commit `703ec31bf`** (dal `fix/feed-watch-later-card-offset`, upstream `dev` `b1241c045` üzerinde):
  `FeedVideoActionsPatch.findThumbnailTop` süre rozetinin dikdörtgenini buluyor, küçük resmin yan boşluğunu
  (`VideoCard.thumbnailInset`) ondan hesaplıyor; düğmenin sağ kenarı süre rozetinin sağ kenarıyla aynı, üst kenar
  daralan küçük resim yüksekliğine göre. Normal düzende boşluk 0 (değişiklik yok). Canlı yayınlarda (süre yok) eski konum.
- **Testler:** kullanıcının test APK'sı #116 (`official_only`, dal) değişiklik göstermedi: kart düzeninde süreyi
  muhtemelen küçük resmin tamamını çizen host çiziyor, rozet dikdörtgeni bulunamıyor. Commit `25ddbe512`: önce
  `FeedViewCountPatch.findThumbnailFrame` (RYD satırının kullandığı) ile küçük resim ve süre rozeti bulunuyor; küçük
  resim host'tan darsa üst kenar ondan, sağ kenar süre rozetinden. Debug logda "Watch later button:" satırı.
  Test APK yt-morphe run 43666916936 (#117).
- **Ortam:** `RAMiK4/yt-morphe` `add_repo` ile oturuma eklenebiliyor (YouTube işlerinde yalnızca bu; `yt-music-morphe` yalnızca Music işlerinde. Kullanıcı derlemeleri
  gerektiğinde Claude'un başlatmasını istedi). Test derlemesi: `patches=dev`, `patches_source=RAMiK4/morphe-patches@<dal>`,
  `official_only=true`, `publish=false`.

### 2026-11-14: Abonelikler Shorts rafında menü yok (upstream issue 4814)

- **Bildirim:** YouTube 21.30.216 + v2.3.0-dev.3; Abonelikler'deki Shorts rafında üç nokta ve uzun basma menü açmıyor,
  beğeni/izlenme rozetleri yok. Ana Sayfa'da çalışıyor.
- **İnceleme:** sorun metni `gh api search/issues` ile okunabiliyor; ekler (log, video) proxy'de 403, kullanıcı yüklüyor.
  Gönderilen logda Abonelikler'e hiç girilmemiş (yalnızca `FEwhat_to_watch`), ipucu yok; ProtoNode "Could not decode"
  hataları `RestoreOriginalTitlesPatch` kaynaklı gürültü. Kullanıcıda (21.44, dev.2, klasik ve kart düzeni) menü ve
  uzun basma çalışıyor; rafta rozet yok (yana kaydırmalı raf, tasarım gereği), tam listede var.
- **Sebep (ikinci log, 2026-11-15):** Abonelikler Shorts rafı menüsünde (`FEsubscriptions_shorts`) yalnızca Share, Hide,
  Send feedback var; kullanıcının "Feed flyout menu filter" listesi üçünü de gizliyor (`LayoutComponentsFilter:
  Hiding popup menu item`), menü boş kalıp açılmıyor. Hata değil, ayar; kod değişikliği yok. Filtre öğe başına
  (`hideFlyoutMenuItems`) çağrıldığı için "hepsi gizlenirse menüyü koru" gibi bir düzeltme yamada liste düzeyinde
  değişiklik ister. Rozetler yana kaydırmalı rafta tasarım gereği yok. Kullanıcıya İngilizce yanıt metni verildi.
- **Test:** güncel yamalarla (`patches=dev`, v2.3.0-dev.5, `official_only`) yt-morphe run 43598382159 (#113). Sorun
  çıkarsa dal `fix/subscriptions-shorts-shelf` (upstream `dev` üzerinde, henüz commit yok). Şüpheliler:
  `FeedVideoActionsPatch.onComponentHostTouch`, `FeedCardLayoutPatch` (shorts_video_cell modelini yeniden kuruyor).

### 2026-11-13: YouTube Minimal / Minimal 2 mini oynatıcı cam görünümü

- **Durum (2026-11-13):** kullanıcı son test APK'yı onayladı ("her şey tamam"). PR dalı **`feat/glass-miniplayer`**
  (`27c6c5c7f`, 4 commit tek commit, upstream `dev` `0b0a55802` üzerinde); çalışma dalı `feat/glass-minimal-miniplayer`
  geçmiş olarak duruyor. Açıklamalı karşılaştırma bağlantısı verildi, PR'ı kullanıcı açacak. Sonraki adım: PR numarasını
  kaydetmek, bakımcı incelemesini takip etmek.

- **İstek:** Minimal (ve uygunsa Minimal 2) mini oynatıcı glass navigation bar ile uyumlu, cam görünümünde olsun.
- **Commit `59e8ec132`** (dal `feat/glass-minimal-miniplayer`, upstream `dev` `404f88e1a` üzerinde): yeni ayar
  `morphe_miniplayer_glass` ("Glass miniplayer", varsayılan açık, yalnızca Minimal/Minimal 2 ve cam navigasyon çubuğu
  açıkken). `MinimalMiniplayerPatch`: çubuk kabı `GlassCapsuleDrawable` (opaklık navigasyon çubuğununki, köşe 16dp,
  yandan 12dp boşluk), konum `watch_player`'dan. Minimal: arkadaki sayfa Android 14+ bulanık (`GlassBackdrop`'a çoklu
  görünüm `draw` eklendi, kaptan önce çizilen kardeş görünümler), altında uygulama arka plan rengi; video 6dp içeride,
  köşeleri outline ile yuvarlak (SurfaceView uymazsa köşe düz kalır); düğmeler yarı saydam. Minimal 2: video camın
  arkasında, kare scrim yerine cam (`Host.isOverVideo`, siyah zemin çizmeden koyu stil). Camda YouTube'un kendi
  yuvarlak köşeleri kapalı. Yerleşik (docked) çubukta köşeler düz.
- **Not:** oturum dalı `ccr-e5e0bdae-gtbbhs` yanlışlıkla fork `main` kopyası olarak gönderildi, işle ilgisi yok (silinebilir).
- **Testler:** derleme kontrolü run 43421599110 yeşil. Kullanıcının ilk denemesi `patches_source` boş olduğu için
  upstream dev sürümüyle derlendi (yeni ayar yoktu). Doğru test: youtube-morphe run 43425809757 (#109, `official_only`,
  `patches_source=RAMiK4/morphe-patches@feat/glass-minimal-miniplayer`) yeşil, cihazda deneme bekleniyor.
- **youtube-morphe (artık `RAMiK4/yt-morphe`) dalı `fix/test-build-name-time` (`0af44c4`):** test APK adına `-b<build>`
  eki, artifact içindeki APK'nın saati `LOCAL_TZ` (Europe/Istanbul) yerel saatine göre (zip saati UTC yazıyordu).
  PR 28 ile `main`'e birleşti.
- **Cihaz denemesi (#109):** kullanıcı "çok iyi görünüyor" dedi. İstekler, commit `4910db7d3`: ilerleme çubuğu camın düz
  alt kenarında (köşe yarıçapında kırpılıyor; görünüm şekliyle bulunuyor: player genişliğinde, ≤12dp, alt kenarı
  player'ın altında, debug logda sınıf/id yazılıyor); yatay modda cam çubuk navigasyon kapsülü genişliğinde ve onun
  ortasında (en az 360dp, kapsül yoksa en çok 480dp; `YouTubeGlassNavigationBar.getCapsuleSpanInWindow`); cam opaklık
  varsayılanı her yerde 20 (YouTube navigasyon 50→20, Music mini oynatıcı 25→20). Navigasyon kapsülü köşesi tam
  yarım yükseklik (hap), çubuk 16dp; kullanıcı soruyor. Büyürken/küçülürken kayma sırasında çubuk opak tema rengine
  dönüyor (`barFill`), video köşesi düz: geçiş anı, kullanıcı "normalse sorun yok" dedi.
- **İkinci deneme:** yatay genişlik ve opaklık onaylandı; ilerleme çubuğu hâlâ köşelere taşıyordu (bulunamamıştı).
  Commit `75d41a1cd`: arama tüm pencerede (RecyclerView'lar hariç), ≤24dp, oynatıcının başına/sonuna hizalı ince
  görünümler (iz ve dolgu ayrı olabilir), her çizimden önce yeniden kırpılıyor. Navigasyon kapsülü köşesi yüksekliğin
  %30'u (`YouTubeGlassNavigationBar.CORNER_RADIUS_FRACTION`, ayar önizlemesi dahil, sekme göstergesi köşeye uyuyor).
  Test APK başlatıldı. Hâlâ taşarsa debug logdaki "Miniplayer progress bar" satırı gerekli.
- **Üçüncü deneme:** %30 köşe onaylandı. Log: "Miniplayer progress bar not found"; çizgi oynatıcının seekbar'ı
  (`SeekbarOnDrawFingerprint`, SponsorBlock `setSeekbarRectangle` mini oynatıcıda right≈1180), ayrı ince görünüm değil.
  Commit `cf3db6127`: görünüm araması kaldırıldı, seekbar `onDraw` başına `MinimalMiniplayerPatch.clipSeekbar` kancası,
  bar modunda kanvas camın düz alt kenarına (köşe yarıçapı kadar içeri) kırpılıyor. Yeni ayar
  `morphe_navigation_bar_glass_round` ("Round glass navigation bar", varsayılan kapalı: %30, açık: %50).
- **Kullanıcı tercihi:** test APK'yı başlatınca bitişini kullanıcı kendisi kontrol eder (bekleme gerekmez, ~4 dk).

### 2026-11-13: Küçük resimde izlenme ve beğeni tek satırda (RYD)

- **Durum (2026-11-13):** kullanıcı son test APK'yı onayladı ("her şey tamam") ve PR'ı dal `feat/feed-like-count-position`
  ile upstream'e açıyor. Sonraki adım: PR numarasını kaydetmek, bakımcı incelemesini takip etmek (dalda çalışmadan önce
  `origin`'den çek, force-push yok).

- **İstek:** Akış küçük resminde sol alttaki izlenme rozetinin (yerinde kalıyor) yanına yatay olarak:
  `[▶][izlenme] | [👍][beğeni] [dikey beğeni/beğenmeme çubuğu][%N]`.
- **Commit `d9091903f`** (dal `claude/morphe-thumbnail-badges-wyg0ny`, upstream `dev` `0306f45b1` üzerinde): yeni ayar
  `morphe_ryd_feed_next_to_view_count` (varsayılan açık, RYD ekranında). `FeedEngagementCountsPatch.placeRow` rozeti
  izlenme rozetinin hemen yanına aynı yükseklik ve yazı boyutunda koyuyor; izlenme rozeti o kenarda köşesiz çiziliyor
  (`FeedViewCountPatch.setBadgeJoined`), araya ince ayırıcı. İzlenme rozeti yoksa satır onun yerinde tek başına.
  Süre rozetine çarpacaksa (dar küçük resim) eski sol üst düzene dönüyor. Shorts'ta başlık çizilene kadar gizli.
- **Testler:** derleme kontrolü run 43359247676 yeşil. Eklerle test APK #100 kırmızı: `quick-download-quality-menu.patch`
  upstream `dev` ucuna (ve `v2.3.0-dev.2`'ye) uymuyor; mod bir sonraki sürüme geçerken yeniden üretilmeli. `v2.3.0-dev.1`
  üzerine taşınmış test dalı `test/thumbnail-badges-row` ile #101. Karar sonrası youtube-morphe'ye `official_only`
  girdisi eklendi (PR 27, birleşti) ve asıl dal yalnızca resmi yamalarla derlendi: **Release YT Morphe #102** (run 43361086444) yeşil, artifact
  `test-build`. Kullanıcı denedi: çalışıyor (ilk açılışta yükleme ara sıra gidip geldi, yeniden açılışta yok).
- **Düzeltmeler (`691547cf7`, `c6b34e46a`):** ayırıcının iki yanında eşit boşluk (izlenme rozeti iç boşluğu ve ikon kenar
  boşluğu hesaba katılıyor); satır sığmazsa izlenme rozetinin üstünde ayrı satır, sonra yazı %90/%80 (kanal Shorts
  ızgarası); ayar listeye döndü `morphe_ryd_feed_counts_position`: Next to view count (varsayılan), Middle right
  vertical (sağ kenar ortası, "Daha sonra izle" altında), Top left vertical (upstream'deki eski düzen);
  `FeedViewCountPatch.EXTRA_MARGIN_DP` 2→0 (süre rozetiyle simetrik). Test APK #104 (run 43368757234) yeşil,
  kullanıcı onayladı ("tam istediğim gibi"). Ayar sağ orta idi (sol yazılmıştı), düzeltildi.
- **Küçük kapaklar (`f789f1546`):** oynatma listesi / kanal Videolar satırlarında süreyi kapak host'u çiziyor, yeri
  bulunamıyordu; `FeedViewCountPatch.estimateDurationBadge` metinden ve yazı ölçeğinden tahmin ediyor (Litho:
  `findThumbnailFrame`, Litho dışı: `updateCompactVideo`). Satır sığmazsa %90/%80, sonra sürenin üstünde. Sağ ortada
  küçük kapakta "Daha sonra izle" boşluğu yok. Test APK #105 (run 43376623130) yeşil, cihazda deneme bekleniyor.
  Kullanıcı onayladı.
- **Son düzeltmeler ve PR dalı (2026-11-13):** en küçük kapaklarda (ekranın kısa kenarının %40'ından dar, ör. oynatma
  listesi satırları) yüzde gösterilmiyor, kanal Videolar sekmesinde gösteriliyor; oynatma listesi satırında kartın
  solundaki süre rozeti (`isThumbnailBadge`'den geçmeyen, `CardInfo.rowBadge`) tanınıyor. Tek commit, upstream `dev`
  `06078d2bc` üzerinde: dal **`feat/feed-like-count-position`** (`300917f88`). Oturum dalı
  `claude/morphe-thumbnail-badges-wyg0ny` eski çalışma geçmişi. Sade açıklamalı karşılaştırma bağlantısı verildi;
  son test APK ile denendikten sonra PR'ı kullanıcı açacak.
- **Derleme düzeltmesi:** değişken adı çakışması (`thumbnailWidth`), ayrı commit `6e4742678` (force-push izni
  verilmedi; dalda 2 commit). Test APK #107 (run 43408786473) yeşil. Derleme kontrolü run 43408791109 ilk denemede
  `QueueRuntimeBoundaryTest` (kuyruk yaması, bizimle ilgisiz) NPE ile düştü, yeniden çalıştırmada yeşil: test ara sıra düşüyor.

### 2026-11-07: Hızlı indir menüsünde kaliteler ve dosya boyutları (YTindir)

- **İstek:** YouTube'daki "Hızlı indir" menüsü (Video 1080p / Ses 192 kbps / Tüm seçenekler) cihaza kaydet
  dalındaki seçim ekranı gibi olsun, tek ekrana sığsın: 2160p 4K ve 1440p 2K (AV1, yoksa VP9), 1080p FHD ve
  720p HD (H.264), yalnızca ses (Opus, M4A, MP3), küçük resim; boyutlar gelsin. 480p yok.
- **Commit `cbfbb45f`** (dal `feat/quick-download-qualities`, upstream `dev` `cd29774f` üzerinde): yalnızca kaliteyi
  uygulayan indiricide (YTindir) yeni menü (`ExternalDownloadButton.showQualityMenu`), boyutlar
  `QuickDownloadFormats` ile `StreamingDataRequest.fetchRequestForDownload`'dan (proto `Format`'a width/height/fps/
  qualityLabel eklendi, `InAppDownloadsPatch.DOWNLOAD_CLIENTS` public). Videoda olmayan kaliteler gizleniyor.
  Intent ekleri: `VIDEO_QUALITY` + `VIDEO_CODEC` (h264/av1), `AUDIO_FORMAT` (opus/m4a/mp3), `TYPE=thumbnail`.
  Derleme kontrolü run 42343221245 başarılı. Yeni metinler yalnızca İngilizce (Crowdin).
- **YTindir tarafı:** `RAMiK4/ytindir` dalı `claude/quick-download-quality-options-hkyzig` (build 68) bu ekleri anlıyor;
  eski YTindir `TYPE=thumbnail`'i video olarak indirir.
- **Son hâl (dal `feat/quick-download-qualities`, 4 commit, son `f8a8d505`):** başlıkta küçük resim, süre, başlık,
  kanal; panel `ThemeUtils.getDialogBackgroundColor()`; 2160p 4K "Best quality", 1440p 2K "Better quality" (AV1/VP9),
  1080p FHD "Recommended", 720p HD "Smaller file" (H.264), fps ve gerçek codec akış okununca; M4A (kbps etiketi,
  "AAC · Source audio"), MP3 (192 kbps, "Opus → MP3 · Recommended"), küçük resim (JPG, "Original size"). Opus yok.
  Gerçek değerler "≈" olmadan, yalnızca okunamayan tahminler "≈" ile. Küçük resim boyutu HEAD ile.
  Son derleme kontrolü run 42355469761, test APK youtube-morphe run 42355471521. Kullanıcı: "çok iyi olmuş".
- **YTindir tarafı:** dal `claude/quick-download-quality-options-hkyzig` (build 70, `860a0c4`); YouTube küçük resmi
  `YoutubeThumbnail` ile doğrudan maxresdefault JPG. Aynı etiketler YTindir'in kalite listesinde de var.
- **YTDLnis:** bu menüyü görmez (`supportsQuickDownloadQuality` yalnızca YTindir), eski Video/Audio/All options menüsü kalır.
- **Karar (2026-11-07):** YouTube tarafı şimdilik tamam. PR açılmayacak: önce YTindir düzeltmeleri yapılıp yeni YTindir
  sürümü yayınlanacak, sonra 4 commit tek commit'e sıkıştırılıp karşılaştırma bağlantısı verilecek (kullanıcı onayıyla).
- **YTindir 2.15.0 yayınlandı (2026-11-07, build 78):** hızlı liste, ekler (`ShareActivity.queueInBackground`),
  geniş videolarda kalite etiketten okunuyor (3840x1920 = 2160p, bu menüdeki `qualityOf` ile aynı mantık).
- **PR hazır (2026-11-07):** commit'ler upstream `dev` `d2383876` üzerine çakışmasız taşınıp tek commit'e sıkıştırıldı:
  yeni dal `feat/quick-download-quality-menu` (`b0bab50b`). Eski dal `feat/quick-download-qualities`'e force-push
  izni verilmediği için o dal olduğu gibi duruyor (artık gereksiz, silinebilir). Derleme kontrolü run 42405289646.
  Upstream PR şablonuna göre başlık ve açıklamalı karşılaştırma bağlantısı kullanıcıya verildi; PR'ı kullanıcı açacak.
- **Tekrar kontrol (2026-11-07):** dal hâlâ upstream `dev` ucunda (`d2383876`), PR henüz açılmamıştı; bağlantı yeniden verildi.
- **Son test (2026-11-07):** youtube-morphe run 42412970551 (PR dalı, `v2.2.0-dev.1` tabanı) cihazda sorunsuz. Son bağlantı verildi:
  YTindir bağlantısız metin, deneysel sürüm kutusu işaretli, "Tested on YouTube 21.44.528 (patches based on v2.2.0-dev.1)".
- **PR açıldı (2026-11-08): #4539.** Bakımcı (LisoUseInAIKyrios) dala "refactor: Simplify the quick download quality
  menu" (`ee1870f3`) commit'ini ekledi ve bizim commit'i küçük bir düzeltmeyle yeniden yazdı (`6587b7a1`).
  Upstream `dev`'deki büyük temizlik commit'i (`2705d3a8`, `getVideoUrl`/`isOpenInPlayer` satır içine alındı)
  `ExternalDownloadButton.java`'da çakıştı: upstream `dev` dala merge edildi (`06e20ff8`, force-push yok), URL satır
  içinde ve `quickExtras` parametresi korunarak çözüldü. Derleme kontrolü run 42456074478 yeşil. Bundan sonra dalda iş
  yapmadan önce `origin`'den çekilecek.
- **Moda eklendi (2026-11-09):** PR birleşmeyi beklerken özellik `RAMiK4/yt-morphe`'ye
  `addons/morphe/quick-download-quality-menu.patch` olarak girdi (PR dalının upstream'e göre farkı; iş akışı resmi kaynağa
  uygular, Morphe içerince atlar, uymazsa derleme durur; TR/RU metinleri `extras/strings`). Sürüm
  `v21.44.528-p2.2.0-dev.2-b95` yayınlandı. Bakımcı dalı değiştirirse yama dosyası yeniden üretilmeli.

### 2026-11-07: YouTube Music cam navigasyon çubuğu (PR 4542 açık)

- Hızlı indir menüsü PR'ı açıldı: upstream PR 4539.
- Eski dal `feat/music-glass-navigation-bar` (`d1dc820b`, ~50 commit geride) force-push yapılmadan yeni dala taşındı:
  **`feat/music-glass-nav-bar`** (`46528ef2`, upstream `dev` `0b7ea38d` üzerinde).
- Çakışma: commit YouTube cam kodunu `shared-youtube`'a (`GlassCapsuleDrawable`, `GlassNavigationBarLayout`,
  `GlassNavigationBarSizePreference`) taşıyor; upstream'deki 0xrxL düzeltmeleri ortak koda işlendi:
  tablette en küçük tuş genişliği (`Buttons.minWidth`, `lastMinButtonWidth`, `getButtonsLayout(appMinWidth)`) ve
  YouTube `CapsuleHost.getCapsule`'da slim status bar. Upstream "blur yalnızca Android 14+" (YouTube) korunuyor.
- Açık karar: Music kendi bulanıklığını Android 12+ RenderEffect (öncesi yazılım) ile çiziyor; YouTube'daki 12/13
  kısıtlaması Music'e uygulanacak mı kullanıcıya soruldu.
- Testler: derleme run 42417396280, YT Music test APK `yt-music-morphe` run 42417411050, YouTube test APK
  `youtube-morphe` run 42417417732 (hepsi başarılı); cihazda deneme bekleniyor, sonra PR bağlantısı.
- Kullanıcı ikisini de denedi, ciddi sorun yok. Bulanıklık kararı: Music'te Android 12+ açık kalıyor, sorun olursa
  karar bakımcılara (PR açıklamasında belirtildi). YT Music 9.45.51 kaynağıyla yeni test APK run 42419605285.
  YouTube debug logunda hata yok (tek toast "You have the latest version", ayarlarda güncelleme denetimi).
  PR karşılaştırma bağlantısı verildi.
- **PR açıldı (2026-11-07): upstream PR 4542**, bakımcı incelemesi bekleniyor.

### 2026-11-07: Glass navigation bar durumu ve YouTube Music cam çubuğu

- Upstream `dev`'de YouTube cam çubuğu PR'larımız (4338, 4426, 4447, 4452) ve 0xrxL'nin sonraki düzeltmeleri var
  (tablette uç tuşlar, gizli mod/bağlantı çubuğu, Android 11 siyah bant, boyut önizlemesi).
- YouTube'da varsayılan opaklık upstream'de **50**. %20 varsayılan yalnızca dal `feat/music-glass-navigation-bar`
  (`d1dc820b`, YouTube Music cam çubuğu, upstream'de PR yok) içinde ve yalnızca Music ayarı için; YouTube için %20
  yapan bir commit hiçbir dalda bulunamadı.

### Önceki işler (özet; ayrıntı `docs/is-gunlugu-arsiv.md`)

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
