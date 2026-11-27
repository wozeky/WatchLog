# WatchLog 🎮

Galaxy Watch 7 (Wear OS) ve Android telefon için ortak kod tabanı ve aynı imzayla çalışan, çevrimdışı Türkçe oyun günlüğü. Sunucu, abonelik, API anahtarı yok.

## Kurulum (bilgisayar gerekmez)

1. [GitHub Releases](https://github.com/wozeky/WatchLog/releases/latest) sayfasından **WatchLog-Phone.apk** ve **WatchLog-Wear.apk** dosyalarını telefona indir. Alternatif olarak Actions > başarılı WatchLog APK çalıştırması > WatchLog-APK artifact ZIP.
2. WatchLog-Phone.apk dosyasını telefonunda aç. Gerekirse yalnızca bu kurulum için dosya yöneticisine bilinmeyen uygulama yükleme izni ver. Kurulumdan sonra izni kapat.
3. Galaxy Watch 7 ile telefonun Galaxy Wearable üzerinden eşleştirilmiş olsun. Saatte Geliştirici seçenekleri > ADB hata ayıklama > Kablosuz hata ayıklama aç. Wear Installer 2 ile saati eşleştir ve **WatchLog-Wear.apk** dosyasını yükle. Kurulumdan sonra hata ayıklamayı kapat.
4. İki cihazda WatchLog'u en az bir kez aç. Telefonda bildirim iznini aç. Kayıt saatten telefona Data Layer üzerinden gelir.
5. Backloggd hesabına yalnızca normal tarayıcıda resmi siteden giriş yap. WatchLog'un şifre, çerez veya token alanı yok.

## v1.2.0 — Yeni Wear OS tasarımı ve çevrimiçi katalog

- Wear OS için ayrı Jetpack Compose launcher, AMOLED siyah arayüz, büyük mavi eylem düğmeleri, durum renkleri ve kaydırılabilir kuyruk.
- Sistemin Wear OS RemoteInput arayüzü ile klavye veya sistem sesli giriş seçenekleri. Virgül, noktalı virgül ve satır sonu toplu kayıt ayırıcılarıdır.
- Telefonun aktarım ekranında seçim gerekli, bekleyen, başarısız ve onaylanan kayıtlar.
- İsteğe bağlı **Çevrimiçi katalog → Kataloğu etkinleştir**: WorkManager bağlantı geldiğinde bekleyen oyun adlarıyla [Wikidata Action API](https://www.wikidata.org/wiki/Help:Data_access) araması yapar. Yalnızca oyun adı gönderilir; parola, hesap adı ve oturum bilgisi gönderilmez. Sonuçlar yerel önbelleğe kaydedilir.
- [Wikidata P5794](https://www.wikidata.org/wiki/Property:P5794) IGDB oyun kimliğini taşır; [Backloggd](https://backloggd.com/about/game-data/) da oyun verisini IGDB'den alır. Tek ve tam eşleşen aday otomatik olarak önerilir; birden fazla aday varsa seçim gerekir. Aday seçildiğinde resmi Backloggd oyun sayfasına bağlanır. Kullanıcı sürümü doğrular; Wikidata verisi eksik/eskiyse resmi arama yedeği kullanılabilir.
- Canlı API kontrolü (27 Kasım 2026): Outlast aramasında Outlast, Outlast II ve Whistleblower için IGDB kimlikleri alındı. Bu, oyun arama ve bağlantı oluşturma entegrasyonudur; Backloggd hesabına otomatik yazma API'si değildir.
- Veri tabanı, UUID ve Data Layer protokolü önceki sürümlerle korunur. Uygulama içinden kayıt silme eklenmedi; kayıtların kaybolmasını önlemeye devam eder.

**Güncelleme:** Önceki sürümlerden geçerken telefon uygulamasında JSON yedeği al ve eşitlemeyi kontrol et; farklı CI imzası nedeniyle gerekirse iki cihazdan eski uygulamayı kaldırıp bu derlemenin iki APK'sını yükle, ardından yedeği geri yükle.

## v1.1.0 — Toplu aktarım

Telefon ana ekranında **Toplu Backloggd aktarımı** ile bekleyen ve başarısız oyunları tek bir oturumda sırayla işleyebilirsin. Bildirim de bu ekrana götürür. Oturum duraklatılabilir ve uygulama yeniden açıldığında sürdürülebilir.

1. İlk oyun sayfasını aç. 21 bilinen oyun için Backloggd'un kendi aramasında doğruladığımız doğrudan bağlantı önerilir; diğer oyunlarda resmi arama açılır. Önerilen sürümün doğru olduğunu kontrol et; gerekirse **Başka sürüm / arama** veya **Eşleşmeyi düzelt** seç.
2. Tarayıcıya ait Custom Tab içinde oturum açabilir, hesabındaki kaydı kontrol edebilir ve kendi kaydını oluşturabilirsin. WatchLog, tarayıcı çerezleri/parolalarına erişmez.
3. WatchLog'a dön ve **Kaydettim ve sıradaki** (veya **Zaten kayıtlı ve sıradaki**) düğmesine bas. Sıradaki resmi oyun sayfası otomatik açılır. Sitede kaydetme ve onay kullanıcıya aittir.
4. Belirsiz oyunlar atlanabilir veya hata olarak işaretlenip daha sonra denenebilir. Oturum sonucunda kalan sayı gösterilir. Arama sonucundan alternatif sürüm seçildiğinde sayfanın bağlantısını WatchLog'a paylaşmak eşleşmeyi doğrular.

**Önemli:** 1.0.0'dan geçiyorsan önce iki cihazın eşitlenmesini bekle ve telefon uygulamasından JSON yedeği al. İlk sürümün CI debug imzası kalıcı olmadığı için Android yeni paketi güncelleme olarak kabul etmeyebilir. Yalnızca yedeğin kaydedildiğinden emin olduktan sonra eski uygulamaları kaldırıp aynı 1.1.0 derlemesinin iki APK'sını kur ve yedeği içeri aktar.

## Günlük kullanım

Saatte **+ Oyun ekle** > isimleri virgül, yeni satır veya noktalı virgülle ayır > İzledim (varsayılan) ya da Oynayıp bitirdim > Kaydet.
Kayıt SQLite'ta saklanır; telefon ve saat yeniden bağlandığında Google Play services Data Layer ile eşitlenir. Telefon internet erişimi kazanınca WorkManager bekleyenler için bildirim oluşturur. Bu işlem OS kısıtlamaları nedeniyle anlık olmayabilir; Şimdi eşitle düğmesi de var.

Telefon uygulamasında Bekleyen > oyun > Backloggd’da ara. Açılan resmi arama sonuçlarından doğru oyunu seç. Arama için yerel yazım hatası ve kısaltma önerileri (GTA 5, RDR2, FNAF 6 vb.) sunulur; bunlar Backloggd katalogunun tamamı değildir. Belirsiz oyunlarda kullanıcı karar verir. İstersen oyun sayfasının URL'sini kopyalayıp WatchLog'a ekle veya tarayıcıdaki Paylaş > WatchLog ile eşleştir.

- Önce oyunun hesabında mevcut olup olmadığını kontrol et. Varsa WatchLog’da **Zaten kayıtlı** seç.
- İzledim: resmi Log düzenleyicide **Medium → Watched**.
- Oynayıp bitirdim: **Played / Completed** seç. Bilmediğin süre/tarihi doldurma.
- Backloggd’da kaydettiğini kontrol edip WatchLog’da **Kaydettim ✓** onayı ver.
- Hata olursa **Başarısız işaretle**; sonra tekrar dene. Bir hata hiçbir kaydı otomatik silmez.

Yerel tekrarlar normalize edilmiş adlar ve bilinen kısaltmalarla engellenir. Onaylanan oyun URL'si de tekrar kontrolünde kullanılır. Önceden hesapta bulunan kayıtlar otomatik okunmaz; resmi sitede kontrol edilmelidir. Eşitleme sırasında iki cihazda birbirinden farklı yazılmış aynı oyunlar için kullanıcı doğrulaması gerekir.

## Entegrasyon kararı (27 Kasım 2026)

- [Backloggd kullanım şartları](https://backloggd.com/about/terms-of-service/): siteye sunduğu arayüzden erişim şartı.
- [Resmî yol haritası](https://backloggd.com/roadmap/): Steam ve CSV içe aktarma henüz geliştirme listesinde.
- [Resmî mobil uygulamalar](https://backloggd.com/mobile/): Android kapalı beta aşamasında, açık beta 2027 ilkbaharı için planlanmış. Yayımlanmış üçüncü taraf yazma API'si doğrulanamadı.
- Doğrulanmış oyun bağlantılarının kaynağı: Backloggd'un 27 Kasım 2026 tarihinde erişilen herkese açık arama sayfaları ([Outlast](https://backloggd.com/search/games/outlast/), [FNAF](https://backloggd.com/search/games/Five%20Nights%20at%20Freddy%27s/), [GTA](https://backloggd.com/search/games/Grand%20Theft%20Auto/), [Red Dead](https://backloggd.com/search/games/Red%20Dead%20Redemption/), [The Last of Us](https://backloggd.com/search/games/The%20Last%20of%20Us/), [MiSide](https://backloggd.com/search/games/MiSide/), [Katana Zero](https://backloggd.com/search/games/Katana%20Zero/)).
- [DenisionSoft/backloggd-mcp](https://github.com/DenisionSoft/backloggd-mcp): gayriresmî, oturum bilgileri/parola ve belgelenmemiş uç noktalar kullanıyor.
- [DanteCampos/Backloggd-Import](https://github.com/DanteCampos/Backloggd-Import): Python/Jupyter tabanlı, oturum/CSRF bilgisi gerektiren bir kişisel aktarım betiği.
- [Backloggd 1.10.0](https://backloggd.com/changelog/1_10_0): Watched seçeneğinin Medium alanında bulunduğunu anlatır.
- [25 Kasım güvenlik bildirimi](https://backloggd.com/security-notices/): oturumların sıfırlandığını ve parola değişimi önerildiğini açıklar.

İzinli, belgelenmiş genel yazma API'si doğrulanamadığı için uygulama gizli uç noktaları çağırmaz, web arayüzünü otomatik manipüle etmez ve hesap bilgisi işlemez. Tam otomatik Backloggd yazımı yerine otomatik cihaz eşitlemesi ve kullanıcı onayı uygulanmıştır. Hesap kontrolü ve kaydetme manuel yapılır.

## Teknik yapı

Native Kotlin, Wear Compose, Android SDK 35, minSdk 28, SQLite, Custom Tabs, WorkManager, Google Play services Wearable Data Layer. Tek uygulama otomatik olarak saat/telefon düzenini seçer. Eşleşme seçenekleri cihazda hesaplanır. Her kaydın kalıcı kimliği, sürümü ve aktarım durumu vardır. Data Layer kalıcı DataItem'ları kullanır; cihaz değişiklikleri sürüm sırasına göre birleştirilir.

## Derleme/test

GitHub Actions JDK 17 + Gradle 8.9 + Android SDK 35 ile birim testleri, lint, debug APK derlemesi ve imza doğrulaması çalıştırır. İki imzalı APK ve SHA-256, başarılı çalıştırmanın artifact'ına ve sürümüne eklenir.

İki cihazda **aynı sürümdeki iki APK'yı** kullan (Data Layer paket/imza eşleşmesini gerektirir). CI debug anahtarları farklı derlemelerde değişebilir: gelecekteki APK güncellemesi için kalıcı bir imza anahtarı düzenlenmelidir; mevcut kayıtların kaybolmaması için uygulamayı kaldırmadan önce telefonda **Yedekle / geri yükle** menüsüyle JSON yedeği al, yeni sürümün iki APK'sını doğru cihazlara kur ve yedeği geri yükle. Kaynakta herhangi bir özel imza anahtarı bulunmaz.

Fiziksel Galaxy Watch 7, Infinix GT 20 Pro ve Backloggd hesabıyla uçtan uca test yapılmamıştır; toplu aktarımda tarayıcı açma/geri dönüş ve gerçek kayıt onayı da cihazda doğrulanmalıdır; cihaz eşleştirme, klavye, ekran, WorkManager ve site kaydetme davranışı cihazda doğrulanmalıdır.
