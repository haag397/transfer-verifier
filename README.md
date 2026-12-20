# Transfer Verifier

اگر بانک وجه را منتقل کند ولی پاسخ به برنامه نرسد، آیا برنامه ممکن است تراکنش را ناموفق ثبت کند؟ اگر دو پردازشگر هم‌زمان پیگیر یک برگشت شوند، آیا ممکن است حساب مشتری دوبار بستانکار شود؟

این برنامهٔ محلی برای بررسی چنین سؤال‌هایی دو ابزار دارد. **بررسی رویدادها** ترتیب اتفاق‌های یک درخواست را می‌سنجد. **بررسی مدل** با TLA+ و TLC ترتیب‌های ممکن را تحت فرض‌های مشخص جست‌وجو می‌کند. برنامه پولی جابه‌جا نمی‌کند، به بانک یا دیتابیس وصل نمی‌شود و سابقه‌ای از درخواست‌ها نگه نمی‌دارد.

| اگر می‌خواهی… | از اینجا شروع کن |
|---|---|
| با یک مثال بفهمی برنامه چه مشکلی را پیدا می‌کند | [آزمایش اول](#first-run) و [خواندن نتیجه](#walkthrough) |
| بفهمی درخواست از کدام کلاس‌ها می‌گذرد | [معماری و نقشهٔ فایل‌ها](#architecture) |
| رویدادهای برنامهٔ دیگری را بررسی کنی | [قرارداد ورودی و قواعد](#events) و [اتصال به یک سرویس دیگر](#adapter) |
| مدل‌ها را بخوانی یا تغییر بدهی | [آموزش مدل‌ها](#models) و [اجرای TLC](#runner) |
| روی کد موجود کاری را ادامه بدهی | [راهنمای تغییر](#maintenance) |
| فقط همین فایل را در اختیار داری و از صفر شروع می‌کنی | [مراحل بازسازی](#rebuild) و [معیار پذیرش](#acceptance) |

<a id="first-run"></a>
## ۱. آزمایش اول

از ریشهٔ پروژه با JDK 21 و Maven 3.9 اجرا کن. اسکریپت راه‌اندازی به Bash، curl و shasum نیاز دارد. اینترنت برای دریافت اولیهٔ وابستگی‌ها و ابزار لازم است.

```bash
bash scripts/setup-tlc.sh
mvn clean verify
java -jar target/transfer-verifier.jar
```

[صفحهٔ محلی](http://127.0.0.1:8187/) را باز کن. در تب «بررسی رویدادها» ورودی پیش‌فرض را اجرا کن. همین آزمایش از ترمینال دوم هم قابل اجراست.

```bash
BASE=http://127.0.0.1:8187/api/v1
curl -fsS -H 'Content-Type: application/json' \
  --data-binary @examples/timeout.json "$BASE/traces/check"
```

محتوای [timeout.json](examples/timeout.json) یک تلاش به نام `A` است.

```json
{
  "operation": "TRANSFER",
  "events": [
    {"attempt":"A","action":"SEND"},
    {"attempt":"A","action":"TIMEOUT"},
    {"attempt":"A","action":"INQUIRY_UNKNOWN"},
    {"attempt":"A","action":"RECORD_FAILURE"}
  ]
}
```

پاسخ برنامه نشان می‌دهد اشکال در تصمیم گام چهارم است.

```json
{"verdict":"VIOLATION","findings":[{"step":4,"rule":"UNCONFIRMED_FAILURE"}]}
```

اگر فعلاً TLC در دسترس نیست، با `mvn -Dtest=TraceVerifierTest,TraceContractTest test` تست‌های رویداد را اجرا کن. با `mvn spring-boot:run` هم می‌توانی صفحه و API رویدادها را بالا بیاوری. اجرای مدل‌ها و مجموعهٔ کامل تست‌ها به فایل TLC نیاز دارد.

<a id="walkthrough"></a>
## ۲. چرا گام چهارم خطاست؟

فرض کن یک دستور انتقال فرستادی. چیزی که در بانک اتفاق افتاده، چیزی که برنامه از بانک شنیده و چیزی که در سیستم خودت ثبت شده سه موضوع جدا هستند.

| گام | رویداد | اطلاعات قطعی برنامه از بانک | نتیجهٔ ثبت‌شده |
|---|---|---|---|
| ۱ | `SEND` | هنوز معلوم نیست | هنوز ثبت نشده |
| ۲ | `TIMEOUT` | پاسخ به‌موقع نرسید | هنوز ثبت نشده |
| ۳ | `INQUIRY_UNKNOWN` | استعلام هم نتیجه را روشن نکرد | هنوز ثبت نشده |
| ۴ | `RECORD_FAILURE` | هنوز معلوم نیست | ناموفق |

برنامه در گام چهارم تصمیمی گرفته که شواهد سه گام قبل آن را تأیید نمی‌کنند. از این چهار رویداد به‌تنهایی نمی‌توان فهمید وجه واقعاً کم شده یا خیر.

دو بار ورودی را در صفحه تغییر بده و نتیجه را مقایسه کن.

1. رویداد آخر را حذف کن. حالا `INCONCLUSIVE` می‌گیری. هنوز نتیجه‌ای ثبت نشده است.
2. به همان سه گام، ابتدا `INQUIRY_SUCCESS` و بعد `RECORD_SUCCESS` را برای `A` اضافه کن. حالا `CONSISTENT` می‌گیری. پاسخ قطعی و ثبت برنامه با هم سازگارند.

### همین مسئله در مدل

در تب «بررسی مدل» اول «ثبت شکست با استعلام بی‌پاسخ» و بعد «انتظار برای نتیجهٔ قطعی» را اجرا کن. در ترمینال با همان متغیر `BASE` می‌توانی هر دو را ببینی.

```bash
curl -fsS -X POST "$BASE/models/timeout-fail/check"
curl -fsS -X POST "$BASE/models/timeout-pending/check"
```

در اجرای اول TLC یک **مثال نقض** پیدا می‌کند. جدول زیر مسیر گزارش‌شده در `trace` را خلاصه می‌کند.

| گام مدل | واقعیت بانک | رکورد برنامه | مرحله |
|---|---|---|---|
| `Initial predicate` | `undecided` | `PENDING` | `sent` |
| `BankDecides` | `SUCCESS` | `PENDING` | `waiting` |
| `Timeout` | `SUCCESS` | `PENDING` | `inquiry` |
| `Exhausted` | `SUCCESS` | `FAILED` | `afterTimeout` |

در مدل، واقعیت بانک یک متغیر مستقل است. بنابراین ابزار می‌تواند نشان بدهد **حداقل یک ترتیب ممکن** داریم که با وجود موفقیت بانک، برنامه شکست ثبت می‌کند. در اجرای دوم سیاست نگه‌داشتن نتیجهٔ نامعلوم در حالت انتظار را انتخاب کرده‌ایم.

```json
{"scenario":"timeout-pending","verdict":"PASS","distinctStates":9,"violated":null,"trace":[]}
```

`PASS` یعنی در ۹ حالت قابل‌دسترسی این مدل قاعدهٔ مشخص‌شده نقض نشد. هنوز ممکن است یک سیستم واقعی به دلیل اجرای ناقص بازیابی، مدت زیادی منتظر بماند. این آزمایش تضمینی برای پایان فرایند، صحت قفل دیتابیس یا درستی کد یک بانک نمی‌دهد.

<a id="architecture"></a>
## ۳. معماری و نقشهٔ فایل‌ها

```text
Browser / curl
  └── VerificationController
       ├── POST /api/v1/traces/check       → TraceVerifier.check → Report
       ├── GET  /api/v1/models             → Scenario.ALL
       └── POST /api/v1/models/{id}/check  → Scenario → TlcRunner
                                                       ├── model.tla + run.cfg
                                                       └── TLC process → parse → Report
```

هر درخواست رویداد یک نقشهٔ تازه از تلاش‌ها می‌سازد. هیچ وضعیت مشترکی بین دو درخواست وجود ندارد. بررسی مدل هم فقط از فهرست ثابت سناریوها استفاده می‌کند. رویدادهای ورودی به TLA+ ترجمه نمی‌شوند. این جداسازی اجازه می‌دهد یک نمونهٔ واقعی را سریع بررسی کنی و سؤال‌های «اگر ترتیب اتفاق‌ها عوض می‌شد چه؟» را مستقل آزمایش کنی.

| محل | مسئولیت و دلیل انتخاب |
|---|---|
| [pom.xml](pom.xml) و [TransferVerifier](src/main/java/dev/transfercheck/TransferVerifier.java) | Java 21 و Spring Boot 3.5.16، راه‌اندازی برنامه، بسته‌بندی JAR اجرایی |
| [application.yaml](src/main/resources/application.yaml) | آدرس محلی، پورت، سخت‌گیری در خواندن JSON و محل ابزار |
| [VerificationController](src/main/java/dev/transfercheck/VerificationController.java) | سه مسیر Spring MVC، اعتبارسنجی بدنه، انتخاب سناریو و پاسخ خطا |
| [TraceVerifier](src/main/java/dev/transfercheck/TraceVerifier.java) | قواعد روی ترتیب رویدادها، مستقل از HTTP و ابزار مدل‌سازی |
| [Scenario](src/main/java/dev/transfercheck/Scenario.java) | اتصال شناسهٔ عمومی به عنوان فارسی، نام مدل، فرض‌ها و قواعد ثابت |
| [models](src/main/resources/models) | سه مدل متناهی که رفتارهای جایگزین را تعریف می‌کنند |
| [TlcRunner](src/main/java/dev/transfercheck/TlcRunner.java) | اجرای محلی TLC در فرایند مجزا، محدودیت منابع و تبدیل خروجی متنی به JSON |
| [static](src/main/resources/static) | صفحهٔ فارسی با HTML، CSS و JavaScript ساده که همین APIها را صدا می‌زند |
| [examples](examples) و [تست‌ها](src/test/java/dev/transfercheck) | نمونه‌های قابل اجرا، تست قواعد، تست HTTP با MockMvc و اجرای واقعی TLC |

هر دو مسیر بررسی همگام هستند. درخواست مدل تا پایان فرایند TLC یا پایان مهلت منتظر می‌ماند. تعداد اجراهای هم‌زمان در هر نمونهٔ برنامه محدود است.

<a id="events"></a>
## ۴. قرارداد رویدادها و منطق تصمیم‌گیری

### ورودی

هر `POST /api/v1/traces/check` با `Content-Type: application/json` مربوط به **یک دستور منطقی** است. انتقال اصلی و برگشت آن دو دستور مستقل‌اند. تلاش دوم برای همان برگشت در همان درخواست برگشت قرار می‌گیرد.

| فیلد | قاعده |
|---|---|
| `operation` | اجباری، یکی از `TRANSFER` و `REVERSAL` |
| `events` | آرایهٔ اجباری با ۱ تا ۲۵۶ عضو غیرتهی به ترتیب وقوع |
| `events[].attempt` | نام مستعار اجباری با الگوی `[A-Z][A-Z0-9_-]{0,15}`، مانند `A` یا `TRY_2` |
| `events[].action` | یکی از ۹ مقدار جدول پایین، اجباری و با حروف بزرگ |
| `maxInquiriesPerAttempt` | اختیاری، عدد صحیح ۱ تا ۲۵۶ برای هر تلاش. حذف یا `null` کنترل سقف را غیرفعال می‌کند |

درخواست با فیلد اضافی، عضو تهی، نام نامعتبر، enum ناشناخته یا عدد به‌جای enum باید خطای ۴۰۰ بگیرد. ترتیب رویدادها همان ترتیب آرایه است. برنامه زمان، شماره حساب یا شناسهٔ واقعی تقاضا نمی‌کند.

### سازگاری ورودی با نسخهٔ فعلی

برای ارسال درخواست، یک شیء JSON با نوع‌های جدول بالا بساز. در بازسازی، بدنه را مستقیماً با Jackson و تنظیمات بخش ۹ به رکورد `Trace` تبدیل کن. اعتبارسنجی Jakarta بعد از تبدیل اجرا می‌شود. برای مثال، در درخواست زیر مقدار سقف پس از تبدیل ۲ است.

```json
{"operation":"TRANSFER","maxInquiriesPerAttempt":"2","events":[{"attempt":"A","action":"SEND"}]}
```

| تغییر در همین درخواست | رفتار API فعلی |
|---|---|
| حذف سقف، `null` یا رشتهٔ خالی `""` | ۲۰۰، سقف غیرفعال |
| سقف `"2"` یا `1.5` | ۲۰۰، به‌ترتیب ۲ و ۱. بخش اعشاری هنگام تبدیل به `Integer` حذف می‌شود |
| سقف `true`، `0` یا `257` | ۴۰۰ |
| مقدار `0` یا `"0"` در `operation` یا `action`، یا فیلد ناشناخته | ۴۰۰ |
| افزودن ` {}` یا ` xyz` بعد از آخرین آکولاد یک درخواست معتبر | ۲۰۰، فقط شیء اول خوانده می‌شود |

این موارد برای آزمون سازگاری API هستند. در نسخهٔ فعلی تنظیمات پیش‌فرض تبدیل عدد و رشته حفظ شده و `FAIL_ON_TRAILING_TOKENS` فعال نیست. در مرورگر، `JSON.parse` کل متن را می‌خواند و در مثال سطر آخر پیش از ارسال خطا می‌دهد. برای آزمون آن سطر از HTTP مستقیم استفاده کن.

### ماشین حالت

برای هر نام مستعار، دو نتیجهٔ مستقل `bank` و `recorded` با مقدار اولیهٔ `UNKNOWN` و یک شمارندهٔ استعلام با مقدار صفر بساز. هر نتیجه می‌تواند `SUCCESS` یا `FAILURE` شود. برای کل درخواست، آخرین تلاش تازه را به‌عنوان `active`، شمار تلاش‌های با موفقیت قطعی و فهرست مرتب `findings` نگه دار.

| رویداد | تغییر حالت |
|---|---|
| `SEND` | تلاش تازه را ایجاد و فعال کن. ارسال دوبارهٔ یک نام موجود، حالت را تغییر نمی‌دهد |
| `TIMEOUT` | نتیجهٔ قبلی را حفظ کن |
| `INQUIRY_UNKNOWN` | یک استعلام حساب کن و نتیجهٔ قبلی را حفظ کن |
| `BANK_SUCCESS` یا `INQUIRY_SUCCESS` | اولین موفقیت قطعی این تلاش را در `bank` ثبت کن |
| `BANK_FAILURE` یا `INQUIRY_FAILURE` | اولین رد قطعی این تلاش را در `bank` ثبت کن |
| `RECORD_SUCCESS` یا `RECORD_FAILURE` | ثبت داخلی را با شواهد مقایسه کن و سپس `recorded` را به آخرین ثبت مشاهده‌شده تغییر بده |

شمارهٔ `step` از ۱ شروع می‌شود. در هر گام می‌توان بیش از یک خطا داشت. در مثال‌های جدول بعدی `A:SEND` یعنی یک عضو JSON با `attempt=A` و `action=SEND`. اگر نام حذف شده، همهٔ رویدادها برای `A` هستند.

| قاعده | چه زمانی گزارش می‌شود؟ | نمونهٔ محرک |
|---|---|---|
| `DUPLICATE_SEND` | ارسال دوبارهٔ یک تلاش موجود | `SEND SEND` |
| `MISSING_SEND` | رویداد برای تلاشی که هنوز ارسال نشده | `TIMEOUT` |
| `ORIGINAL_RESENT` | تلاش تازه برای همان انتقال اصلی | `A:SEND B:SEND` |
| `RETRY_WITHOUT_CONFIRMED_FAILURE` | در برگشت، دست‌کم یکی از دو شرط تأیید شکست قبلی توسط بانک یا ثبت آن در برنامه برقرار نیست | `A:SEND A:TIMEOUT B:SEND` |
| `RETRY_LIMIT_EXCEEDED` | شروع تلاش سوم یا بیشتر برای برگشت | `A:SEND B:SEND C:SEND` |
| `INQUIRY_LIMIT_EXCEEDED` | اولین استعلام اضافهٔ همان تلاش | با سقف ۱، `SEND INQUIRY_UNKNOWN INQUIRY_SUCCESS` |
| `CONFLICTING_BANK_RESULTS` | دو نتیجهٔ قطعی متضاد برای یک تلاش | `SEND BANK_FAILURE INQUIRY_SUCCESS` |
| `MULTIPLE_BANK_SUCCESSES` | بیش از یک تلاش متفاوت موفق شده است | `A:SEND A:BANK_SUCCESS B:SEND B:BANK_SUCCESS` |
| `STALE_ATTEMPT_WRITE` | ثبت برای تلاش قدیمی بعد از شروع تلاش تازه | `A:SEND B:SEND A:RECORD_FAILURE` |
| `TERMINAL_OVERWRITE` | تغییر یک ثبت نهایی به نتیجهٔ مخالف در همان تلاش | `SEND BANK_SUCCESS RECORD_SUCCESS RECORD_FAILURE` |
| `UNCONFIRMED_SUCCESS` | ثبت موفقیت بدون نتیجهٔ قطعی بانک | `SEND RECORD_SUCCESS` |
| `UNCONFIRMED_FAILURE` | ثبت شکست بدون نتیجهٔ قطعی بانک | `SEND TIMEOUT RECORD_FAILURE` |
| `BANK_RECORD_MISMATCH` | نتیجهٔ بانک و ثبت داخلی مخالف‌اند، به هر ترتیب که برسند | `SEND BANK_SUCCESS RECORD_FAILURE` |

### ترتیب دقیق بررسی برای بازسازی

1. در `SEND` تکراری فقط `DUPLICATE_SEND` را اضافه کن و به گام بعد برو. برای نام تازه، اگر تلاش قبلی هست، اول نوع عملیات را بررسی کن. انتقال اصلی مجاز به ارسال دوم نیست. در برگشت باید هر دو مقدار قبلی `FAILURE` باشند. بعد اگر برگشت است و دست‌کم دو تلاش داریم، خطای سقف را هم اضافه کن. حتی اگر ارسال تازه غیرمجاز بود آن را به نقشه اضافه و فعال کن تا خطاهای بعدی پنهان نمانند.
2. اگر رویداد دیگری برای نام ناشناخته رسید، فقط `MISSING_SEND` را گزارش کن و به گام بعد برو. در سه رویداد `INQUIRY_*` با سقف فعال ابتدا شمارنده را زیاد کن. فقط در `limit + 1` خطای سقف بده و همان پاسخ را هم پردازش کن.
3. در شواهد بانک، نتیجهٔ متناقض را گزارش و نتیجهٔ قطعی اول را حفظ کن. تکرار همان جواب قطعی بی‌اثر است. در اولین نتیجهٔ قطعی هر تلاش، ابتدا موفقیت‌های متمایز را بشمار و سپس مغایرت با ثبت قبلی را بررسی کن.
4. هنگام ثبت داخلی به ترتیب قدیمی‌بودن تلاش، تغییر ثبت نهایی و نبود یا مغایرت شواهد بانک را بررسی کن. سپس حتی در صورت نقض، ثبت مشاهده‌شده را نگه دار. پاسخ دیررس، خطای قبلی را از گزارش حذف نمی‌کند.
5. اگر فهرست خطاها خالی نیست `VIOLATION` بده. اگر خالی است و تلاش فعال نتیجهٔ ثبت‌شده ندارد `INCONCLUSIVE` بده. در باقی موارد `CONSISTENT` بده. در دو حالت آخر `findings` آرایهٔ خالی است.

برای نمونه، `SEND → RECORD_FAILURE → BANK_SUCCESS` در گام ۲ خطای `UNCONFIRMED_FAILURE` و در گام ۳ خطای `BANK_RECORD_MISMATCH` می‌دهد. اگر بانک شکست را تأیید کند و برنامه همان شکست را ثبت کند، خروجی `CONSISTENT` است. این واژه سازگاری گزارش را نشان می‌دهد و به معنی موفقیت مالی نیست.


<a id="models"></a>
## ۵. خواندن و بازسازی مدل‌ها

### TLA+ و TLC به زبان ساده

در TLA+ می‌نویسیم سیستم در شروع چه وضعیتی دارد و در هر گام چه تغییرهایی مجاز است. TLC از حالت‌های اولیه شروع می‌کند، تغییرهای مجاز را دنبال می‌کند و دنبال حالتی می‌گردد که قاعده را نقض کند. قاعده‌ای که باید در تمام حالت‌های قابل‌دسترسی درست بماند **ناوردا** یا `Invariant` نام دارد.

برای خواندن [Interbank.tla](src/main/resources/models/Interbank.tla) از یک تصمیم شروع کن. همهٔ استعلام‌های فوری بی‌پاسخ مانده‌اند. آیا وضعیت را شکست بگذاریم؟

```tla
Exhausted == /\ phase = "inquiry"
             /\ db' = IF FailOnUnknown THEN "FAILED" ELSE "PENDING"
             /\ phase' = "afterTimeout" /\ UNCHANGED bank
NoFalseFailure == bank = "SUCCESS" => db # "FAILED"
```

- `==` تعریف و `=` برابری است. `/\` یعنی «و» و `\/` یعنی «یا».
- `phase` مقدار فعلی است و `phase'` مقدار گام بعد. `UNCHANGED bank` یعنی این گام واقعیت بانک را تغییر نمی‌دهد.
- `=>` یعنی «اگر … آنگاه …» و `#` یعنی نابرابری. اگر بانک موفق شده باشد، رکورد داخلی نباید `FAILED` باشد.
- `FailOnUnknown` در طول یک اجرای مدل ثابت است. تغییرش در اجرای بعدی سیاست دیگری را آزمایش می‌کند.

### سناریوهای قابل اجرا

`GET /api/v1/models` این هفت سناریو را به ترتیب جدول برمی‌گرداند. هر عضو شامل `id`، `model`، `title`، `assumptions` به‌صورت رشته و `invariants` به‌صورت آرایه است. نام فایل مدل با حروف بزرگ و کوچک ستون مدل و پسوند `.tla` ساخته می‌شود.

| id | model | title | assumptions | انتظار |
|---|---|---|---|---|
| `timeout-fail` | Interbank | ثبت شکست با استعلام بی‌پاسخ | `FailOnUnknown = TRUE` | `VIOLATION` در `NoFalseFailure` |
| `timeout-pending` | Interbank | انتظار برای نتیجهٔ قطعی | `FailOnUnknown = FALSE` | `PASS` با ۹ حالت |
| `reversal-confirmed` | Reversal | برگشت مجدد فقط پس از رد قطعی | `RetryUnknown = FALSE` | `PASS` با ۵۵ حالت |
| `reversal-unknown` | Reversal | برگشت مجدد با نتیجهٔ نامعلوم | `RetryUnknown = TRUE` | `VIOLATION` در `AtMostOneCredit` |
| `stable-key` | Idempotency | کلید ثابت با ثبت اتمی | `StableKey = TRUE AtomicClaim = TRUE` | `PASS` با ۲۲ حالت |
| `new-key` | Idempotency | تولید کلید تازه برای درخواست تکراری | `StableKey = FALSE AtomicClaim = TRUE` | `VIOLATION` در `AtMostOneSend` |
| `non-atomic` | Idempotency | بررسی کلید بدون ثبت اتمی | `StableKey = TRUE AtomicClaim = FALSE` | `VIOLATION` در `AtMostOneSend` |

برای پیاده‌سازی هر ماژول، ثابت‌های جدول را در `CONSTANT` یا `CONSTANTS` و وضعیت را در `VARIABLES` تعریف کن. `vars` یک tuple شامل همهٔ متغیرهاست. `Init` حالت‌های شروع و `Next` اجتماع انتخاب‌های مجاز است. در هر عمل، متغیرهایی که تغییرشان صریحاً تعیین نشده‌اند باید در `UNCHANGED` بیایند. تعریف مشترک رفتار `Spec == Init /\ [][Next]_vars` است. این تعریف امکان گام بدون تغییر را هم می‌دهد. شرطی برای اجبار پیشرفت تعریف نشده است.

### مدل انتقال و پاسخ گم‌شده

[Interbank](src/main/resources/models/Interbank.tla) از `EXTENDS TLC` استفاده می‌کند. در ابتدا `bank="undecided"`، `db="PENDING"` و `phase="sent"` است. `Next` یکی از شش عمل زیر است.

| عمل | شرط اجرا | تغییر |
|---|---|---|
| `BankDecides` | `sent` | بانک یکی از `SUCCESS` یا `FAILED` را انتخاب می‌کند و مرحله `waiting` می‌شود |
| `Reply` | `waiting` | نتیجهٔ بانک در `db` کپی و مرحله `done` می‌شود |
| `Timeout` | `waiting` | فقط مرحله به `inquiry` می‌رود |
| `Confirmed` | `inquiry` | نتیجهٔ بانک در `db` کپی و مرحله `done` می‌شود |
| `Exhausted` | `inquiry` | مطابق قطعه‌کد بالا، مرحله به `afterTimeout` می‌رود |
| `NightlyJob` | `afterTimeout` و `db="PENDING"` | نتیجهٔ بانک در `db` کپی و مرحله `done` می‌شود |

این مدل تعداد استعلام‌ها و فاصلهٔ زمانی آن‌ها را در یک تصمیم خلاصه کرده است. `NightlyJob` فقط نام یک عمل در مدل است. برنامهٔ Java زمان‌بندی شبانه یا اتصال بانکی ندارد.

### مدل برگشت و خطر واریز دوباره

[Reversal](src/main/resources/models/Reversal.tla) از `EXTENDS Naturals` استفاده می‌کند. فرض کن پاسخ برگشت `A` به برنامه نرسیده است. اگر بانک قبلاً پول را واریز کرده و استعلام نتیجه‌ای نداده باشد، حتی **یک بار** تلاش تازه می‌تواند موجب واریز دوم شود.

- دو پردازشگر با `Nodes == {1,2}` داریم. ابتدا `bank` یکی از `SUCCESS` یا `FAILED`، تلاش `attempt="A"`، وضعیت `status="PENDING"` و شمار ارسال‌های مجدد `sends=0` است. `observed` تابعی از شمارهٔ پردازشگر به مقدار اولیهٔ `"idle"` است. `credits` در موفقیت اولیه یک و در شکست اولیه صفر است.
- `Read(n)` فقط وقتی تلاش `A` هنوز منتظر و پردازشگر `idle` است مجاز است. مشاهدهٔ آن پردازشگر می‌تواند نتیجهٔ واقعی بانک یا `"unknown"` شود. هر پردازشگر فقط یک بار می‌خواند.
- `Commit(n)` در یک گام اتمی دوباره شرط تلاش `A` و وضعیت `PENDING` را بررسی می‌کند. مشاهده باید یکی از سه نتیجهٔ ممکن باشد. رد قطعی یا مشاهدهٔ نامعلوم همراه با `RetryUnknown=TRUE` باعث تغییر تلاش به `B` و تبدیل همان پردازشگر به `winner` می‌شود. در سایر حالت‌ها تلاش همان `A` و پردازشگر `done` می‌شود. فقط مشاهدهٔ موفقیت، `status` را به `SUCCESS` تغییر می‌دهد.
- `Send(n)` فقط برای `winner` اجرا می‌شود. وضعیت پردازشگر به `sent` می‌رود و هر دو شمارندهٔ `sends` و `credits` یک واحد زیاد می‌شوند. برای سنجش خطر دوبار واریز فرض شده تلاش تازه موفق می‌شود.
- `Next` برای یک `n` دلخواه از `Nodes` یکی از سه عمل بالا را اجرا می‌کند. ناورداها به ترتیب `AtMostOneRetry == sends <= 1` و `AtMostOneCredit == credits <= 1` هستند.

در مثال نقض `reversal-unknown`، مقدار اولیهٔ `credits` یک است. پردازشگر اول نتیجهٔ نامعلوم می‌خواند، مجوز ارسال `B` می‌گیرد و آن را می‌فرستد. حالا `sends=1` و `credits=2` است. سقف تلاش رعایت شده ولی قاعدهٔ واریز نقض شده است.

### مدل کلید ثابت و رقابت دو پردازشگر

[Idempotency](src/main/resources/models/Idempotency.tla) از `EXTENDS Naturals` و دو پردازشگر استفاده می‌کند. هر دو یک دستور مشترک را دریافت کرده‌اند. `Key(n) == IF StableKey THEN 1 ELSE n` تعیین می‌کند کلیدشان یکی است یا هرکدام کلید جداگانه دارند.

- ابتدا `workers` هر پردازشگر را به `"ready"` نگاشت می‌کند، مجموعهٔ `claimed` خالی و `sends=0` است.
- `Read(n)` پردازشگر آماده را در صورت وجود کلید در مجموعه به `duplicate` و در غیر این صورت به `checked` تبدیل می‌کند.
- `Claim(n)` فقط از `checked` اجرا می‌شود. اگر `AtomicClaim` فعال و کلید همان لحظه در مجموعه باشد، وضعیت `duplicate` می‌شود. در بقیهٔ حالت‌ها وضعیت `owner` می‌شود. مجموعه در همین گام با `{Key(n)}` اجتماع می‌گیرد.
- مالک می‌تواند `Send(n)` را اجرا کند، `sent` شود و شمار ارسال‌ها را یکی افزایش دهد، یا با `Crash(n)` به `stopped` برود و کلید را همچنان در مجموعه باقی بگذارد. `Next` برای یکی از دو پردازشگر یکی از چهار عمل را انتخاب می‌کند. قاعده `AtMostOneSend == sends <= 1` است.

در `non-atomic` ترتیب `Read(1) → Read(2) → Claim(1) → Send(1) → Claim(2) → Send(2)` مجاز است. هر دو ابتدا کلید را آزاد دیدند. در `stable-key` هنگام ثبت حق ارسال، پردازشگر دوم متوجه مالک قبلی می‌شود. در `new-key` حتی ثبت اتمی هم دو کلید متفاوت را دو دستور مستقل می‌بیند.

**مرز تضمین** مهم است. اگر مالک پس از ثبت کلید و پیش از ارسال از کار بیفتد، `sends=0` همچنان قاعده را رعایت می‌کند. «حداکثر یک بار» انجام نهایی را تضمین نمی‌کند. صحت قفل واقعی، اعتبار داده‌های مشتری، جمع مبالغ، ماندهٔ حساب و رفتار شبکه خارج از این سه مدل‌اند.

<a id="runner"></a>
## ۶. قرارداد اجرای مدل و مدیریت خطا

`POST /api/v1/models/{id}/check` بدون بدنه اجرا می‌شود. فقط شناسه‌های جدول مجازند. کاربر مسیر فایل، فرمان سیستم، متن مدل یا مقدار ثابت‌ها را ارسال نمی‌کند. `Scenario.config()` تنظیم را از داده‌های ثابت می‌سازد. نمونهٔ `reversal-confirmed` چنین است.

```text
SPECIFICATION Spec
CONSTANTS RetryUnknown = FALSE
INVARIANTS AtMostOneRetry AtMostOneCredit
CHECK_DEADLOCK FALSE
```

بررسی بن‌بست برای این مدل‌های دارای حالت پایانی خاموش است. در نتیجه از `PASS` نمی‌توان نبود بن‌بست را نتیجه گرفت.

### اجرای قابل تکرار

1. [اسکریپت راه‌اندازی](scripts/setup-tlc.sh) فایل [tla2tools.jar نسخهٔ 1.8.0](https://github.com/tlaplus/tlaplus/releases/download/v1.8.0/tla2tools.jar) را با HTTPS، دنبال‌کردن تغییر مسیر فقط روی HTTPS و مهلت ۱۲۰ ثانیه در فایل موقت زیر `tools/` دریافت می‌کند. هش را پیش از جایگزینی بررسی می‌کند و فایل موقت را در خروج پاک می‌کند.
2. مقدار مورد انتظار SHA-256 در اسکریپت و اجراکننده یکسان است.

   ```text
   b6cd3c359d6b9f5ee8af6699fb8e0e87606cbbff644954fbe79fd8f4b68da6f7
   ```
3. مسیر پیش‌فرض `tools/tla2tools.jar` نسبت به پوشهٔ اجرای برنامه است. متغیر `TLC_JAR` مسیر جایگزین را تعیین می‌کند. روی سیستم آفلاین می‌توان فایل بررسی‌شده را از قبل در همین مسیر گذاشت.
4. `TlcRunner` با `Semaphore(2)` و `tryAcquire()` هم‌زمان حداکثر دو اجرا را در هر JVM می‌پذیرد. برای هر اجرا پوشهٔ موقت جدا بساز، ابزار را به `tlc.jar` کپی کن، هش **همان کپی** را بررسی کن و بعد مدل را از `classpath:models/{model}.tla` همراه `run.cfg` در آن پوشه قرار بده.
5. با `ProcessBuilder` از `java.home/bin/java` استفاده کن. هر آرگومان یک عضو جدا باشد. نمونهٔ زیر مربوط به پوشهٔ موقت مدل برگشت است.

   ```text
   java -Xmx192m -XX:+UseParallelGC -cp tlc.jar tlc2.TLC -workers 1 -cleanup -noGenerateSpecTE -config run.cfg Reversal.tla
   ```

6. خروجی عادی و خطا را در `output.txt` همان پوشه ادغام کن. مهلت انتظار فرایند ۱۵ ثانیه است. در خروج، فرایند زنده را متوقف کن، پوشهٔ موقت را پاک کن و ظرفیت گرفته‌شده را حتی در صورت خطا آزاد کن. در صورت وقفه، پرچم وقفهٔ ترد را بازیابی کن.

### ترتیب جست‌وجو در TLC

برای بازتولید مسیر نقض با یک worker ترتیب انتخاب‌های مدل را حفظ کن. در `Interbank` انتخاب `BankDecides` به شکل `bank' \in {"SUCCESS","FAILED"}` است و عمل‌های `Next` به ترتیب جدول بخش ۵ قرار دارند. در دو مدل دیگر `Nodes == {1,2}` را به‌کار ببر و قبل از انتخاب عمل، پردازشگر را انتخاب کن.

```tla
\* Reversal, in Init
bank \in {"FAILED","SUCCESS"}
\* Reversal, in Read(n)
\E r \in {bank,"unknown"} : observed' = [observed EXCEPT ![n] = r]
\* Reversal
Next == \E n \in Nodes : Read(n) \/ Commit(n) \/ Send(n)
\* Idempotency
Next == \E n \in Nodes : Read(n) \/ Claim(n) \/ Send(n) \/ Crash(n)
```

در اجرای مرجع با TLC 1.8.0، پیش از توقف در `timeout-fail`، `reversal-unknown`، `new-key` و `non-atomic` به‌ترتیب ۸، ۳۵، ۲۲ و ۲۸ حالت متمایز دیده شد. تغییر ترتیب شروع در مدل برگشت می‌تواند شمار را از ۳۵ به ۲۹ برساند و همان مسیر `Initial predicate → Read(1) → Commit(1) → Send(1)` را بدهد. برای صحت مدل، قاعده و مسیر نقض را بررسی کن. برای تطبیق دقیق خروجی، شمار حالت‌ها را هم مقایسه کن. همیشه این مقادیر را از اجرای واقعی ابزار بخوان.

### تبدیل خروجی ابزار به گزارش

`Report` مدل پنج فیلد دارد. `scenario` شناسهٔ سناریو، `verdict` نتیجه، `distinctStates` تعداد حالت‌های متمایز دیده‌شده، `violated` نام قاعدهٔ نقض‌شده یا `null` و `trace` فهرست مرتب گام‌هاست. هر گام یک `action` و یک نگاشت رشته به رشته به نام `values` دارد. داده‌های TLA+ به همان شکل متنی نگه داشته می‌شوند.

- در خروجی `N states generated, M distinct states found` مقدار `M` را بخوان. در صورت نقض، این تعداد مربوط به زمان توقف است و ممکن است همهٔ حالت‌ها را پوشش ندهد.
- فقط کد خروج صفر به‌همراه عبارت `Model checking completed. No error has been found.` و شمار حالت معتبر، `PASS` می‌دهد. `violated=null` و `trace=[]` است.
- برای `VIOLATION` کد خروج ۱۲، شمار حالت، عبارت `Error: Invariant NAME is violated.`، عضویت `NAME` در قواعد همان سناریو و دست‌کم یک گام لازم است.
- از هر سطر `State N: <...>` نام عمل را تا پیش از ` line ` بردار. سطرهای بعدی با پیشوند `/\ ` را روی اولین ` = ` به نام و مقدار تقسیم کن و به همان گام بیفزا. خروجی ناقص یا ناشناخته خطای اجراست.

### قرارداد خطاهای HTTP

بررسی کامل، حتی با نتیجهٔ `VIOLATION`، پاسخ ۲۰۰ دارد. برای خطاهای جدول، بدنهٔ `ProblemDetail` با `type` برابر `about:blank`، عنوان استاندارد HTTP، `status` عددی، متن دقیق `detail` و مسیر درخواست در `instance` برگردان.

| HTTP | علت | متن دقیق `detail` |
|---|---|---|
| ۴۰۰ | خطای خواندن بدنه یا اعتبارسنجی رویدادها | `Expected TRANSFER or REVERSAL and 1 to 256 ordered events with an attempt alias and a known action` |
| ۴۰۴ | شناسهٔ سناریوی ناشناخته | `Unknown scenario` |
| ۴۲۹ | هر دو ظرفیت اجرای TLC درگیرند | `Both model workers are busy` |
| ۵۰۰ | خروجی ناقص یا غیرمنتظرهٔ TLC | `Unexpected TLC output` |
| ۵۰۰ | خطای ورودی و خروجی یا در دسترس نبودن الگوریتم هش | `Cannot run model checker` |
| ۵۰۳ | فایل ابزار وجود ندارد یا فایل معمولی نیست | `Run scripts/setup-tlc.sh first` |
| ۵۰۳ | هش ابزار با مقدار مورد انتظار تفاوت دارد | `Expected TLC v1.8.0 with pinned checksum` |
| ۵۰۳ | وقفهٔ ترد هنگام انتظار | `Model check interrupted` |
| ۵۰۴ | پایان مهلت اجرای TLC | `Model check timed out` |

در کنترلر، برای هر دو استثنای `HttpMessageNotReadableException` و `MethodArgumentNotValidException` همان پاسخ ۴۰۰ را با `ProblemDetail.forStatusAndDetail` بساز. برای `ResponseStatusException` بدنهٔ `ex.getBody()` را برگردان. رابط کاربری پیام را از `detail` می‌خواند. نمونهٔ پاسخ برای شناسهٔ ناشناخته در زیر آمده است.

```json
{"type":"about:blank","title":"Not Found","status":404,"detail":"Unknown scenario","instance":"/api/v1/models/bad/check"}
```

<a id="adapter"></a>
## ۷. اتصال به یک سرویس دیگر

فرض کن می‌خواهی منطق یک سرویس انتقال را در محیط تست بررسی کنی. یک آداپتور در تست‌های همان سرویس بساز. ورودی این برنامه فقط رویدادهایی است که آداپتور استخراج می‌کند.

1. یک دستور منطقی را انتخاب کن. به اولین تلاش بانکی نام `A` بده. اگر همان برگشت بعد از شکست قطعی واقعاً دوباره ارسال شد، تلاش تازه را `B` بنام. پاسخ دیررس و استعلامِ تلاش قبلی همچنان متعلق به `A` هستند.
2. در مرز ارسال واقعی رویداد `SEND` ثبت کن. ساختن یک درخواست در حافظه یا خواندن رکورد قبلی به معنی ارسال نیست. اگر یک ارسال را در دو لایه لاگ کرده‌ای، آن را دوبار نشمار.
3. پاسخ مستقیم قطعی را به `BANK_SUCCESS` یا `BANK_FAILURE` تبدیل کن. پایان مهلت پاسخ مستقیم `TIMEOUT` است. برای هر استعلام دقیقاً یک رویداد از خانوادهٔ `INQUIRY_*` بساز. اگر قرارداد ارائه‌دهنده نتیجهٔ «یافت نشد» را صریحاً شکست نهایی اعلام نکرده است، از `INQUIRY_UNKNOWN` استفاده کن.
4. برای بررسی ثبت واقعی، `RECORD_*` را پس از commit موفق بساز. در آزمایش با مخزن شبیه‌سازی‌شده، مشاهدهٔ فراخوانی ذخیره فقط قصد ثبت را نشان می‌دهد. این محدودیت را در گزارش تست بنویس.
5. ترتیب علّی را حفظ کن. اگر لاگ چند پردازشگر ترتیب قطعی را نشان نمی‌دهد، این ابهام را گزارش کن. فهرست را با مقصد یا مبلغ یکسان به هم وصل نکن. فقط نام‌های مستعار و نوع رویدادها را بفرست.

[reversal.json](examples/reversal.json) یک نمونهٔ کامل برگشت است. شکست بانک برای `A` تأیید و ثبت شده، پس `B` مجاز است. اگر رویداد `RECORD_FAILURE` را از این نمونه حذف کنی، گام ارسال `B` با `RETRY_WITHOUT_CONFIRMED_FAILURE` گزارش می‌شود. از این آزمایش می‌توان به‌عنوان اولین تست آداپتور استفاده کرد.

<a id="maintenance"></a>
## ۸. راهنمای ادامهٔ کار

قبل از تغییر، یک ورودی کوچک پیدا کن که رفتار فعلی را نشان بدهد. مشخص کن خروجی مطلوب چه تفاوتی دارد. با فایل‌های ردیف مرتبط شروع کن و اگر قرارداد مشترک است، مصرف‌کنندگان دیگر را هم بررسی کن.

| تغییر درخواستی | نقطهٔ شروع | چه چیزی باید دوباره بررسی شود؟ |
|---|---|---|
| افزودن قاعده یا رویداد | `TraceVerifier.Action` و `check` | ترتیب خطاها، یک مثال مجاز و یک مثال نقض در `TraceVerifierTest`، پیام فارسی `app.js` و قرارداد رویدادها |
| تغییر JSON، اعتبارسنجی یا HTTP | رکوردهای `TraceVerifier`، `VerificationController` و `application.yaml` | `TraceContractTest`، ورودی نامعتبر در `VerificationTest`، چهار فایل نمونه و مصرف‌کنندهٔ مرورگر |
| آزمایش فرض جدید در مدل موجود | `Scenario.ALL` و ثابت‌های همان مدل | شناسهٔ یکتا، عنوان، نتیجهٔ واقعی TLC، شمار سناریوها و تست HTTP فهرست |
| افزودن رفتار یا قاعدهٔ مدل | فایل `.tla` مربوط و `Scenario` | حالت‌های قابل‌دسترسی، نام ناوردا، مسیر نقض، توضیح مدل و ترجمهٔ قاعده در `app.js` |
| ارتقای TLC | `scripts/setup-tlc.sh` و `TlcRunner` | نسخه و هر دو هش، متن خروجی، کد خروج، هر هفت سناریو و مسیر خطای ابزار |
| تغییر ظاهر | `static/index.html`، `style.css` و `app.js` | تب‌ها، ارسال JSON، نمایش خطا و مسیر نقض، عرض موبایل و دسکتاپ |

مثلاً برای بررسی «اقدام مجدد بعد از استعلام نامعلوم»، دو محل مرتبط داریم. `Reversal.tla` نشان می‌دهد یک سیاست چه پیامدی می‌تواند داشته باشد. `TraceVerifier.check` می‌گوید توالی ثبت‌شده با سیاست فعلی سازگار هست یا خیر. برای اضافه‌کردن یک آزمایش فرضی کافی است سناریو و تست مدل را بررسی کنی. اگر خود سیاست پذیرش رویدادها تغییر می‌کند، تکلیف هر دو مسیر را صریحاً تعیین کن.

اگر شمار حالت‌های یک مدل عوض شد، قبل از تغییر عدد تست بررسی کن چه حالت جدیدی قابل‌دسترسی شده یا کدام مسیر حذف شده است. اگر یک نمونهٔ عمداً معیوب ناگهان `PASS` شد، بررسی کن قاعده هنوز در `run.cfg` حضور دارد و مسیر نقض به‌اشتباه حذف نشده است.

<a id="rebuild"></a>
## ۹. بازسازی از یک پوشهٔ خالی

هدف، بازسازی رفتار قابل مشاهدهٔ این نسخه است. مشخصات ورودی، قواعد، مدل‌ها و آزمون‌های لازم در همین سند آمده‌اند. فایل‌های پیوندشده برای مطالعهٔ پیاده‌سازی موجود هستند. برای بازسازی به دادهٔ مشتری، حساب بانکی، دسترسی به یک مخزن دیگر یا فایل محرمانه نیاز نداری.

### مرحلهٔ اول، اسکلت و تنظیمات

یک پروژهٔ Maven با مختصات `dev.transfercheck:transfer-verifier:1.0.0` و والد `org.springframework.boot:spring-boot-starter-parent:3.5.16` بساز. `java.version` را ۲۱ و `build.finalName` را `transfer-verifier` بگذار. از `spring-boot-starter-web`، `spring-boot-starter-validation`، `spring-boot-starter-test` با scope تست و `spring-boot-maven-plugin` استفاده کن.

```text
pom.xml
README.md
.gitignore
scripts/setup-tlc.sh
examples/{timeout,recovered,reversal,inquiry-limit}.json
src/main/java/dev/transfercheck/
  TransferVerifier.java
  VerificationController.java
  TraceVerifier.java
  Scenario.java
  TlcRunner.java
src/main/resources/
  application.yaml
  models/{Interbank,Reversal,Idempotency}.tla
  static/{index.html,style.css,app.js}
src/test/java/dev/transfercheck/
  TraceVerifierTest.java
  TraceContractTest.java
  VerificationTest.java
```

کلاس `TransferVerifier` را با `@SpringBootApplication` و متد `main` بساز. مسیرهای `target/`، `tools/*.jar`، `.idea/`، `*.iml`، `*.log` و `.env*` را از Git خارج نگه دار. محتوای `application.yaml` چنین است.

```yaml
server:
  address: 127.0.0.1
  port: 8187
spring:
  application:
    name: transfer-verifier
  jackson:
    deserialization:
      fail-on-unknown-properties: true
      fail-on-numbers-for-enums: true
verifier:
  tlc-jar: ${TLC_JAR:tools/tla2tools.jar}
```

پورت با `SERVER_PORT` قابل تغییر است. سرویس احراز هویت ندارد و برای استفادهٔ محلی روی loopback طراحی شده است.

### مرحلهٔ دوم، بررسی یک توالی

در `TraceVerifier` دو enum ورودی `Operation` و `Action` و enum داخلی `Outcome` بساز. شکل رکوردها به صورت زیر است.

```java
record Event(String attempt, Action action) {}
record Trace(Operation operation, Integer maxInquiriesPerAttempt, List<Event> events) {}
record Finding(int step, String rule) {}
record Report(String verdict, List<Finding> findings) {}
```

محدودیت‌های بخش ۴ را با Jakarta Validation شامل اعتبارسنجی بازگشتی اعضای آرایه اعمال کن. متد `static Report check(Trace trace)` را طبق ترتیب همان بخش بنویس. سپس در کنترلر `@RestController` با پایهٔ `/api/v1` بدنه را با `@Valid @RequestBody` بگیر. موارد نامعتبر و JSON ناخوانا را به ۴۰۰ نگاشت کن. نخستین معیار تحویل، بازتولید پاسخ گام چهارم در بخش ۱ و دو تغییر بخش ۲ است.

### مرحلهٔ سوم، مدل‌ها و قرارداد گزارش

سه مدل بخش ۵ را با همان متغیرها، مقادیر اولیه، شرط‌ها و ناورداها پیاده کن. `Scenario` یک record با فهرست ثابت `ALL` و متد `config()` است. `TlcRunner` را یک سرویس Spring با یک محدودکنندهٔ مشترک بین درخواست‌های همان برنامه بساز. قرارداد بخش ۶ را اجرا کن. دو رکورد گزارش در دو کلاس جدا تعریف می‌شوند.

```java
// Scenario.java
public record Scenario(String id, String model, String title, String assumptions, List<String> invariants) {}

// Inside TlcRunner
record Step(String action, Map<String, String> values) {}
record Report(String scenario, String verdict, int distinctStates, String violated, List<Step> trace) {}
```

تست‌های Java در بستهٔ `dev.transfercheck` مستقیماً از این امضاها استفاده می‌کنند. سازنده و متدها باید در همان بسته قابل دسترسی باشند.

| عضو | قرارداد |
|---|---|
| `Scenario.ALL` | `static final List<Scenario>` به ترتیب جدول بخش ۵ |
| `Scenario.config()` | `String` با چهار سطر بخش ۶ و یک خط جدید در انتها |
| `TlcRunner(@Value("${verifier.tlc-jar}") String jar)` | ورودی رشته است. داخل سازنده با `Path.of(jar).toAbsolutePath()` مسیر را بساز |
| `Report run(Scenario scenario)` | متد نمونه برای اجرای ابزار و بازگرداندن `TlcRunner.Report` |
| `static Report parse(Scenario scenario, int exit, String output)` | تحلیل خروجی بدون اجرای فرایند. برای خروجی ناقص حتی با کد صفر، `ResponseStatusException` با وضعیت ۵۰۰ بده |

برای تست نبود ابزار، بدون Spring با `new TlcRunner(jar.toString())` یک مسیر ناموجود بده و `run(Scenario.ALL.getFirst())` را صدا بزن. بعد در همان مسیر فایل نامعتبر بساز و دوباره همان نمونه را فراخوانی کن. دو خطای ۵۰۳ باید به‌ترتیب پیام راه‌اندازی و پیام عدم تطابق هش را بدهند.

دو مسیر مدل را در کنترلر کامل کن. پاسخ‌ها JSON مستقیم‌اند. فهرست، آرایه‌ای از هفت عضو است. در حالت نقض، مسیر را از خروجی واقعی ابزار بساز. اعداد جدول برای آزمون خروجی‌اند و نباید جای اجرای ابزار را بگیرند.

### مرحلهٔ چهارم، رابط و نمونه‌ها

صفحهٔ فارسی با `lang="fa"` و `dir="rtl"` بساز. سربرگ شامل نام Transfer Verifier و عبارت «محیط محلی · بدون اتصال به بانک» است. زیر عنوان «بررسی انتقال وجه» دو تب «بررسی مدل» و «بررسی رویدادها» قرار دارند. در شروع تب مدل فعال و اولین سناریو انتخاب شده است.

| بخش | مشخصات ظاهری و رفتاری |
|---|---|
| صفحه | عرض محتوا `min(1080px,92%)`، فونت Tahoma با اندازهٔ ۱۵ پیکسل، زمینهٔ `#f4f6fa` و سربرگ `#15233c` |
| کارت‌ها | ورودی سمت راست و نتیجه سمت چپ با نسبت عرض ۱ به ۱٫۱۵، فاصلهٔ ۲۲ پیکسل، زمینهٔ سفید، شعاع ۱۷ و فاصلهٔ داخلی ۲۵ پیکسل |
| موبایل | در عرض ۷۸۰ پیکسل و کمتر، ورودی بالای نتیجه قرار می‌گیرد و فاصلهٔ داخلی کارت‌ها ۱۷ پیکسل است |
| اجرا و نتیجه | دکمهٔ تمام‌عرض «اجرای بررسی» با رنگ `#007566`، وضعیت اولیه «آمادهٔ بررسی»، رنگ نقض `#b43e23` و بخش بازشوندهٔ «مشاهدهٔ JSON» |
| نمایش داده | کد و JSON چپ‌به‌راست با فونت monospace و اندازهٔ ۱۳ پیکسل. با تغییر تب، سناریو یا ورودی، نتیجهٔ قبلی را پاک کن |

برای منابع محلی، خط‌مشی `Content-Security-Policy` را در یک تگ `meta` با مقدار `default-src 'self'; base-uri 'none'; form-action 'none'` قرار بده.

- هنگام بارگذاری، فهرست مدل‌ها را بخوان. با انتخاب سناریو، شرح فارسی مدل و نام قواعد را نشان بده. با دکمهٔ اجرا، شناسهٔ انتخابی را در مسیر مدل قرار بده.
- در تب رویدادها، مثال بخش ۱ را از ابتدا در یک textarea بگذار. JSON را پیش از ارسال از نظر نحوی بررسی کن. هنگام انتظار، کنترل‌ها را غیرفعال و در پایان دوباره فعال کن.
- معنی فارسی نتیجه، تعداد حالت‌ها یا خطاهای شماره‌دار، مقادیر گام‌ها و JSON قابل بازکردن را نشان بده. خطاهای ابزار و شبکه را از گزارش نقض جدا نمایش بده. مقادیر را با `textContent` درج کن. فایل‌های CSS و JS محلی‌اند.
- چهار فایل نمونه را از جدول پذیرش پایین بساز. هر مورد به قالب JSON بخش ۱ تبدیل می‌شود. نام مستعار هر عضو صریح باشد. سقف را فقط برای نمونهٔ چهارم بگذار.

<a id="acceptance"></a>
## ۱۰. معیار پذیرش و تست‌ها

| فایل نمونه | عملیات | ترتیب رویدادها | انتظار |
|---|---|---|---|
| [timeout.json](examples/timeout.json) | TRANSFER | `A:SEND A:TIMEOUT A:INQUIRY_UNKNOWN A:RECORD_FAILURE` | `VIOLATION`، گام ۴، `UNCONFIRMED_FAILURE` |
| [recovered.json](examples/recovered.json) | TRANSFER | `A:SEND A:TIMEOUT A:INQUIRY_UNKNOWN A:BANK_SUCCESS A:RECORD_SUCCESS` | `CONSISTENT` |
| [reversal.json](examples/reversal.json) | REVERSAL | `A:SEND A:TIMEOUT A:BANK_FAILURE A:RECORD_FAILURE B:SEND B:BANK_SUCCESS B:RECORD_SUCCESS` | `CONSISTENT` |
| [inquiry-limit.json](examples/inquiry-limit.json) | TRANSFER با سقف ۲ | `A:SEND A:TIMEOUT A:INQUIRY_UNKNOWN A:INQUIRY_UNKNOWN A:INQUIRY_FAILURE A:RECORD_FAILURE` | `VIOLATION`، گام ۵، `INQUIRY_LIMIT_EXCEEDED` |

```bash
mvn -Dtest=TraceVerifierTest test
mvn -Dtest=TraceContractTest test
mvn -Dtest=VerificationTest test
mvn clean verify
```

نسخهٔ فعلی ۶۲ تست دارد. برای بازسازی، علاوه بر شمار تست‌ها، رفتار مورد انتظار را بررسی کن.

| مجموعه | تعداد | معیار |
|---|---|---|
| [TraceVerifierTest](src/test/java/dev/transfercheck/TraceVerifierTest.java) | ۱۹ | آزمون مستقیم ترتیب رویدادها، هر ۱۳ قاعده، نتیجهٔ باز، پاسخ دیررس، تکرار پاسخ یکسان، موفقیت و شکست معتبر و تلاش مجاز برگشت |
| [TraceContractTest](src/test/java/dev/transfercheck/TraceContractTest.java) | ۲۸ | MockMvc با چهار نمونه، هشت ترکیب استعلام و ثبت، مرزهای ۰، ۱، ۲۵۶ و ۲۵۷ برای طول و سقف، پنج نام نامعتبر و سه حالت تلاش دوم با سقف مستقل |
| [VerificationTest](src/test/java/dev/transfercheck/VerificationTest.java) | ۱۵ | سه مدل سالم با تعداد حالات دقیق، چهار مثال نقض با نام قاعده و مسیر، فهرست و شناسهٔ ناشناخته، خطاهای ابزار، شکست بدون مدرک و پنج بدنهٔ نامعتبر |

### هشت حالت استعلام و ثبت

در هر مورد از `TraceContractTest`، ابتدا برای تلاش `A` دنبالهٔ `SEND → TIMEOUT` و پاسخ استعلام جدول را بفرست. پیش از ثبت، هر هشت مورد باید `INCONCLUSIVE` باشند. سپس رویداد ثبت را در گام چهارم اضافه کن. هر نام خطا در جدول یعنی `VIOLATION` با همان قاعده در گام ۴.

| عملیات | استعلام | ثبت | انتظار |
|---|---|---|---|
| هر دو عملیات | `INQUIRY_UNKNOWN` | `RECORD_FAILURE` | `UNCONFIRMED_FAILURE` |
| هر دو عملیات | `INQUIRY_UNKNOWN` | `RECORD_SUCCESS` | `UNCONFIRMED_SUCCESS` |
| `TRANSFER` | `INQUIRY_FAILURE` | `RECORD_SUCCESS` | `BANK_RECORD_MISMATCH` |
| `TRANSFER` | `INQUIRY_SUCCESS` | `RECORD_FAILURE` | `BANK_RECORD_MISMATCH` |
| `REVERSAL` | `INQUIRY_SUCCESS` | `RECORD_SUCCESS` | `CONSISTENT` |
| `TRANSFER` | `INQUIRY_FAILURE` | `RECORD_FAILURE` | `CONSISTENT` |

### بررسی نهایی

- با HTTP مستقیم، ورودی‌های مرزی بخش ۴ و متن دقیق خطاهای قابل بازتولید بخش ۶ را بررسی کن. برای مدل‌های معیوب نام قاعده، ترتیب گام‌ها و شمار حالت‌های دیده‌شده را ثبت کن.

- رویداد تکراری `BANK_SUCCESS` برای همان تلاش نباید دو موفقیت شمرده شود. برای دو تلاش مختلف، موفقیت هر دو باید `MULTIPLE_BANK_SUCCESSES` ایجاد کند.
- آرایهٔ خالی، عضو `null`، عضو `{}`، عمل عددی و فیلد اضافه باید HTTP ۴۰۰ بگیرند. نام‌های `a`، `1`، `A B`، `A/B` و `ABCDEFGHIJKLMNOPQ` نامعتبرند.
- در برگشت با سقف ۱، یک استعلام شکست قطعی برای `A` و ثبت همان شکست، سپس یک استعلام موفق برای `B` و ثبت موفقیت باید `CONSISTENT` باشد. استعلام نامعلوم برای `B` همراه ثبت موفقیت باید `VIOLATION` بدهد.
- نبود فایل، تغییر هش و خروجی ناقص ابزار نباید به `PASS` تبدیل شوند. برای سناریوی ناموجود ۴۰۴ بگیر. برای هر چهار مدل معیوب، وجود گام‌ها و مقادیر قابل‌خواندن را هم بررسی کن.
- در پایان، JAR را اجرا کن. هر دو تب را با یک نمونهٔ سالم و یک نقض بررسی کن. اگر بخشی را اجرا نکرده‌ای، در گزارش تحویل مشخص کن.

### متن آماده برای واگذاری کار

**ادامهٔ پروژه**

> این README را بخوان و تغییر درخواستی من را در نسخهٔ موجود پیاده کن. اول از نقشهٔ فایل‌ها و جدول راهنمای تغییر، مسیر مرتبط را پیدا کن. رفتار فعلی را با کد و یک تست کوچک بررسی کن. اگر سند با کد اختلاف دارد، اختلاف را توضیح بده. قراردادهای خارج از محدودهٔ درخواست را حفظ کن. تست‌های مرتبط، نمونه‌ها و همین سند را هماهنگ کن. تغییر رفتار، نتیجهٔ تست‌ها و موارد بررسی‌نشده را گزارش بده.

**بازسازی از صفر**

> از یک پوشهٔ خالی با همین سند Transfer Verifier را بساز. مراحل بخش ۹ را به ترتیب انجام بده. قواعد بخش ۴، سه مدل بخش ۵ و قرارداد اجرای بخش ۶ را پیاده کن. هر هفت سناریو را با TLC واقعی و چهار نمونهٔ رویداد را از طریق API آزمایش کن. نمونه‌ها ساختگی باشند. برای تست‌ها به دادهٔ خصوصی یا سرویس خارجی بانکی وابسته نشو. در پایان دستور اجرا، نتیجهٔ معیارهای بخش ۱۰ و تفاوت‌های باقی‌مانده را تحویل بده.
