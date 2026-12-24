[readme_md (1).md](https://github.com/user-attachments/files/36801175/readme_md.1.md)
<div dir="rtl">

# Mini-TCP: شبیه‌سازی لایه انتقال مطمئن بر بستر UDP (جاوا)

## ۱. معرفی پروژه و خلاصه عملکرد

پروژه **Mini-TCP** یک پیاده‌سازی آموزشی و مهندسی از مکانیزم‌های اصلی پروتکل **TCP** در لایه کاربرد (بر بستر سوکت‌های **UDP**) با زبان جاوا است. هدف این پروژه، انتقال مطمئن فایل روی یک کانال غیرمطمئن است که به‌صورت نرم‌افزاری خطاهای واقعی شبکه — شامل **از دست رفتن بسته (Packet Loss)**، **خرابی بیتی (Bit Corruption)**، **تأخیر انتشار (Delay)** و **به‌هم‌ریختگی ترتیب بسته‌ها (Reordering)** — را شبیه‌سازی می‌کند.

در این سامانه، فرستنده و گیرنده پیش از انتقال داده یک اتصال رسمی برقرار می‌کنند، فایل را با یکی از ۴ مود انتقال (`RAW`، `STOP_AND_WAIT`، `GBN` یا `SR`) ارسال می‌کنند، در طول انتقال مکانیزم‌های تخمین RTT/RTO، کنترل جریان (Flow Control) و کنترل ازدحام (TCP Reno / TCP Tahoe) را اعمال می‌کنند، و در پایان با قطع اتصال چهارمرحله‌ای، سلامت فایل دریافتی را با مقایسه هش **SHA-256** تأیید می‌نمایند.

## ۲. قابلیت‌های پیاده‌سازی‌شده

### الف) بخش‌های اجباری (Mandatory)

| کد | قابلیت | خلاصه پیاده‌سازی در پروژه |
| :---: | :--- | :--- |
| **M1** | **قالب بسته و تشخیص خطا** | هدر باینری ۱۷ بایتی در `Packet` شامل شماره ترتیب، شماره تصدیق، پرچم‌ها، پنجره، طول داده و چک‌سام ۱۶ بیتی اینترنتی در `ChecksumUtil` (مکمل یک) |
| **M2** | **کانال غیرمطمئن (Unreliable Channel)** | شبیه‌سازی افت بسته، دستکاری بیتی، تأخیر و به‌هم‌ریختگی ترتیب روی UDP در `UnreliableChannel` بدون اعمال خطا روی بسته‌های کنترلی |
| **M3** | **مدیریت اتصال (Handshake & Teardown)** | برقراری اتصال سه‌مرحله‌ای (`SYN → SYN-ACK → ACK`) همراه با تبادل متادیتا (`META / META-ACK`) و قطع اتصال چهارمرحله‌ای (`FIN → ACK → REPORT/ACK → FIN → ACK`) به همراه فاز واقعی `TIME_WAIT` در `ConnectionManager` |
| **M4** | **انتقال پایه و توقف-انتظار** | پیاده‌سازی حالت خام بدون اطمینان (`RawSender`) جهت مقایسه و پروتکل مطمئن `StopAndWaitSender` با تایمر و ارسال مجدد |
| **M5** | **پنجره لغزان Go-Back-N و تخمین RTT** | پیاده‌سازی `GbnSender` با ACK تجمعی، ارسال مجدد سریع پس از ۳ عدد Duplicate ACK و تخمین پویای `EstRTT`، `DevRTT` و `RTO` (الگوریتم Jacobson/Karels با Backoff نمایی) در `RttEstimator` |
| **M6** | **کنترل ازدحام TCP Reno و نمودارها** | پیاده‌سازی کامل ماشین حالت `SLOW_START`، `CONGESTION_AVOIDANCE` و `FAST_RECOVERY` در `TcpRenoController` و ذخیره نمودار تحول پنجره (`cwnd_plot.png`) |

### ب) بخش‌های امتیازی (Bonus)

| کد | قابلیت امتیازی | خلاصه پیاده‌سازی در پروژه |
| :---: | :--- | :--- |
| **B1** | **کنترل جریان (Flow Control & ZWP)** | مدیریت بافر محدود سمت گیرنده در `BoundedReceiveBuffer` با قابلیت شبیه‌سازی مصرف‌کننده کُند (`slowReadDelayMs`)، اعلان پویا `rwnd` در هدر ACKها و کاوش پنجره صفر (Zero-Window Probing با پرچم `FLAG_PROBE`) در `FlowController` |
| **B2** | **پروتکل Selective Repeat (SR)** | نگهداری تایمر مستقل برای هر بسته در `SelectiveRepeatSender`، ارسال مجدد انتخابی تنها برای بسته منقضی‌شده، و بافر بازچینی بسته‌های خارج از ترتیب در `ReorderBuffer` |
| **B3** | **مقایسه TCP Tahoe و TCP Reno** | پیاده‌سازی `TcpTahoeController` (بازگشت به `cwnd = 1` و `SLOW_START` در ۳ عدد Dup-ACK)، دستور `compare_cc` در کنسول و تولید نمودار مقایسه‌ای `tahoe_vs_reno.png` |
| **B4** | **داشبورد زنده و رابط گرافیکی (GUI)** | پیاده‌سازی پنجره پایش لحظه‌ای `LiveDashboard` (نمایش زنده `cwnd`، `ssthresh`، وضعیت، RTT/RTO و Throughput) و رابط گرافیکی تعاملی `GuiApp` (با JavaFX) همراه با شنودگر رویداد شبکه `Tap` برای نمایش تصویری بسته‌ها |

## ۳. ساختار فایل‌ها و معماری پروژه

پروژه با معماری ماژولار در ۵ پکیج مجزا داخل پوشه `src/` طراحی شده است:

<div dir="ltr">

```text
Mini-TCP/
├── src/
│   ├── model/                      # مدل‌های داده و قراردادهای مشترک
│   │   ├── Packet.java             # ساختار هدر ۱۷ بایتی، پرچم‌ها، سریال‌سازی و DEFAULT_MSS = 500
│   │   ├── ChannelConfig.java      # تنظیمات خطاهای کانال (loss, corrupt, delay, reorder)
│   │   ├── FileMetadata.java       # متادیتای توافقی (نام فایل، حجم، مود، تأخیر برگشت)
│   │   ├── IntegrityReport.java    # گزارش سلامت پایانی گیرنده (بایت دریافتی، بسته‌های گمشده، SHA-256)
│   │   ├── TransferMode.java       # مودهای انتقال: RAW, STOP_AND_WAIT, GBN, SR
│   │   └── TransferStats.java      # ساختار ذخیره آمار انتقال، Throughput، Goodput و وضعیت سلامت
│   │
│   ├── net/                        # لایه شبکه، اتصال، کانال و کنترل جریان
│   │   ├── UnreliableChannel.java  # شبیه‌ساز کانال غیرمطمئن UDP با ScheduledExecutorService
│   │   ├── ChecksumUtil.java       # محاسبه و اعتبارسنجی چک‌سام ۱۶ بیتی (One's Complement)
│   │   ├── ConnectionManager.java  # مدیریت Handshake سه‌مرحله‌ای، Teardown چهارمرحله‌ای و TIME_WAIT
│   │   ├── FlowController.java     # تنظیم پنجره فرستنده بر اساس rwnd و اجرای Zero-Window Probe
│   │   ├── BoundedReceiveBuffer.java # بافر محدود و Thread-Safe گیرنده برای کنترل جریان
│   │   └── Tap.java                # رابط ثبت و ارسال رویدادهای لحظه‌ای بسته‌ها برای مصورسازی GUI
│   │
│   ├── transport/                  # الگوریتم‌های لایه انتقال و موتور گیرنده
│   │   ├── TransferStrategy.java   # اینترفیس مشترک همه الگوریتم‌های ارسال
│   │   ├── RawSender.java          # ارسال خام روی UDP بدون تصدیق و بازارسال
│   │   ├── StopAndWaitSender.java  # ارسال توقف-انتظار با تایم‌اوت پویا
│   │   ├── GbnSender.java          # ارسال Go-Back-N با Fast Retransmit و کنترل ازدحام/جریان
│   │   ├── SelectiveRepeatSender.java # ارسال Selective Repeat با تایمر مجزا برای هر بسته
│   │   ├── ReceiverEngine.java     # موتور دریافت فایل در هر ۴ مود و محاسبه SHA-256
│   │   ├── ReorderBuffer.java      # بافر نگهداری و تحویل پیوسته بسته‌های خارج از ترتیب در SR
│   │   └── RttEstimator.java       # تخمینگر EWMA برای EstRTT، DevRTT و RTO با Exponential Backoff
│   │
│   ├── congestion/                 # الگوریتم‌های کنترل ازدحام و رسم نمودار
│   │   ├── CongestionController.java # اینترفیس ماشین حالت کنترل ازدحام و تاریخچه CwndSample
│   │   ├── TcpRenoController.java  # پیاده‌سازی TCP Reno (Slow Start, CA, Fast Recovery)
│   │   ├── TcpTahoeController.java # پیاده‌سازی TCP Tahoe (بازگشت به Slow Start در ۳ Dup-ACK)
│   │   └── CwndPlotter.java        # رسم نمودار cwnd/ssthresh از روی لیست CwndSample
│   │
│   └── ui/                         # رابط کاربری متنی (CLI)، داشبورد زنده و رابط گرافیکی (GUI)
│       ├── SenderMain.java         # ترمینال تعاملی فرستنده و اجرای دستورات
│       ├── ReceiverMain.java       # سرور گیرنده و ذخیره‌سازی فایل‌ها در received_files/
│       ├── GuiApp.java             # اپلیکیشن گرافیکی کامل برای شبیه‌سازی و تست تصویری
│       ├── LiveDashboard.java      # پنجره نمایش لحظه‌ای متریک‌های انتقال
│       ├── MetricsListener.java    # اینترفیس شنود رویدادهای cwnd، RTT و Throughput
│       └── CwndPlotter.java        # ذخیره نمودار cwnd_plot.png و نمودار مقایسه‌ای tahoe_vs_reno.png
│
├── sample.bin                      # فایل نمونه برای تست CLI (۵۱۲ کیلوبایت)
├── gui_sample.bin                  # فایل نمونه برای تست GUI (۵۰۰ کیلوبایت)
├── cwnd_plot.png                   # نمونه خروجی نمودار پنجره ازدحام
├── tahoe_vs_reno.png               # نمونه خروجی نمودار مقایسه Reno و Tahoe
├── received_files/                 # پوشه ذخیره فایل‌های دریافتی توسط گیرنده
└── README.md                       # مستندات پروژه
```

</div>

## ۴. ساختار بسته (`Packet`) و پروتکل کنترلی

هر بسته Mini-TCP شامل یک **هدر ۱۷ بایتی** با ترتیب بایتی Big-Endian و بخش داده (`payload` با پیش‌فرض `DEFAULT_MSS = 500` بایت) است:

| بایت‌ها | طول | فیلد | توضیح |
| :---: | :---: | :--- | :--- |
| `0..3` | ۴ بایت | `seqNum` | شماره ترتیب بسته (`int`) |
| `4..7` | ۴ بایت | `ackNum` | شماره تصدیق (`int`) |
| `8` | ۱ بایت | `flags` | بیت‌ماسک پرچم‌ها: `SYN(0x01)`، `ACK(0x02)`، `FIN(0x04)`، `DATA(0x08)`، `META(0x10)`، `REPORT(0x20)`، `PROBE(0x40)` |
| `9..12` | ۴ بایت | `window` | اندازه پنجره آزاد گیرنده (`rwnd` بر حسب بایت) |
| `13..14` | ۲ بایت | `payloadLength` | طول بخش داده به بایت (`uint16`) |
| `15..16` | ۲ بایت | `checksum` | چک‌سام ۱۶ بیتی اینترنتی روی کل هدر و داده |

## ۵. پیش‌نیازها و پیکربندی

* **نسخه جاوا (SDK):** **JDK 23** (و یا JDK سازگار با JavaFX 23، به دلیل استفاده از `record`، Switch Expressions، `java.util.HexFormat` و کتابخانه **JavaFX**).
* **وابستگی رابط گرافیکی:** **JavaFX SDK 23** (برای اجرای نسخه گرافیکی `GuiApp`؛ سایر بخش‌های شبکه‌سازی، CLI و رسم نمودار PNG صرفاً با کتابخانه استاندارد جاوا پیاده‌سازی شده‌اند).
* **پیکربندی پارامترهای کانال:** پارامترهای کانال غیرمطمئن (`lossRate`، `corruptRate`، `delayMs` و `reorderRate`) در کلاس `ChannelConfig` اعتبارسنجی می‌شوند (`[0.0, 1.0]` برای نرخ خطاها و `>= 0` برای تأخیر) و به‌صورت پویا از طریق آرگومان‌های دستور `send` در کنسول `SenderMain` یا کنترل‌های رابط گرافیکی `GuiApp` تنظیم می‌شوند.

## ۶. راهنمای گام‌به‌گام کامپایل و اجرا

### مرحله ۱: کامپایل کل پروژه

در ریشه پوشه `Mini-TCP` (در PowerShell، CMD یا ترمینال لینوکس/WSL) دستور زیر را اجرا کنید (در صورت استفاده از JavaFX SDK مجزا، مسیر پوشه `lib` آن را با `--module-path` مشخص کنید):

<div dir="ltr">

```bash
javac --module-path /path/to/javafx-sdk-23/lib --add-modules javafx.controls,javafx.fxml -d out src/model/*.java src/net/*.java src/congestion/*.java src/transport/*.java src/ui/*.java
```

</div>

*(اگر از JDK دارای JavaFX یکپارچه یا محیط IntelliJ IDEA با SDK 23 تنظیم‌شده استفاده می‌کنید، بدون نیاز به `--module-path` مستقیم کامپایل و اجرا می‌شود.)*

### مرحله ۲: اجرا در حالت ترمینال (CLI)

**ترمینال اول — اجرای گیرنده (`ReceiverMain`):**

<div dir="ltr">

```bash
java -cp out ui.ReceiverMain
```

</div>

*(پورت پیش‌فرض گیرنده در کنسول چاپ می‌شود و فایل‌های دریافتی در پوشه `received_files/` ذخیره می‌گردند.)*

**ترمینال دوم — اجرای فرستنده (`SenderMain`):**

<div dir="ltr">

```bash
java -cp out ui.SenderMain 127.0.0.1 <RECEIVER_PORT>
```

</div>

*(به جای `<RECEIVER_PORT>` همان پورتی را وارد کنید که `ReceiverMain` روی آن در حال گوش دادن است؛ مثلاً `9000` یا `9876`.)*

### مرحله ۳: اجرا در حالت رابط گرافیکی (GUI)

برای اجرای نسخه گرافیکی تعاملی با نمایش زنده بسته‌ها و نمودارها:

<div dir="ltr">

```bash
java --module-path /path/to/javafx-sdk-23/lib --add-modules javafx.controls,javafx.fxml -cp out ui.GuiApp
```

</div>

## ۷. راهنمای دستورات کنسول (`SenderMain`)

پس از اجرای `SenderMain`، دستورات زیر در خط فرمان تعاملی (`> `) در دسترس هستند:

| دستور | توضیح | مثال |
| :--- | :--- | :--- |
| `send <file> [<mode> <loss> <corrupt> <delay_ms> <reorder>]` | ارسال فایل با مود و پارامترهای کانال مشخص و چاپ جدول آمار و وضعیت سلامت | `send sample.bin GBN 0.05 0.02 20 0` |
| `mode <RAW\|SAW\|GBN\|SR>` | تنظیم مود پیش‌فرض انتقال برای دستورهای بعدی | `mode SR` |
| `cwnd <RENO\|TAHOE>` | انتخاب الگوریتم کنترل ازدحام فعال | `cwnd RENO` |
| `plot` | ذخیره نمودار تحول `cwnd` و `ssthresh` آخرین انتقال در `cwnd_plot.png` | `plot` |
| `compare_cc <file>` | اجرای پیاپی انتقال با Reno و Tahoe تحت شرایط یکسان و ذخیره نمودار `tahoe_vs_reno.png` | `compare_cc sample.bin` |
| `dashboard` | باز کردن پنجره `LiveDashboard` برای مشاهده لحظه‌ای متریک‌ها | `dashboard` |
| `sha <file>` | محاسبه و نمایش هش SHA-256 یک فایل محلی | `sha sample.bin` |
| `help` | نمایش راهنمای دستورات | `help` |
| `exit` / `quit` | خروج از برنامه فرستنده | `exit` |

### ساختار خروجی آمار انتقال

در پایان هر دستور `send`، بلوک خلاصه شامل `Mode`، `Status` (`OK` / `CONNECTION_ERROR` / `INVALID_INPUT`)، `File`، تعداد کل بسته‌های ارسالی، `Retransmissions`، `FastRtx`، `Timeouts`، `Completion Time`، `Throughput`، `Goodput`، مقادیر نهایی `EstRTT / RTO` و نتیجه تطبیق هش (`Integrity: MATCH / MISMATCH / NONE`) چاپ می‌شود.

## ۸. سناریوهای تست پیشنهادی برای ارزیابی

| شماره | سناریو و هدف تست | دستور پیشنهادی در `SenderMain` | خروجی مورد انتظار |
| :---: | :--- | :--- | :--- |
| **۱** | **خط پایه بدون اطمینان (`RAW`)** | `send sample.bin RAW 0.1 0.05 10 0` | انتقال سریع بدون بازارسال، مشاهده بسته‌های گمشده و نتیجه `Integrity: MISMATCH` |
| **۲** | **توقف و انتظار (`Stop-and-Wait`)** | `send sample.bin SAW 0.05 0.05 20 0` | کشف خرابی چک‌سام، بازارسال پس از Timeout، محاسبه RTT/RTO و `Integrity: MATCH` |
| **۳** | **Go-Back-N و کنترل ازدحام Reno** | `send sample.bin GBN 0.05 0.02 20 0` و سپس `plot` | مشاهده لاگ‌های `[RTX_FAST]` و `[TIMEOUT]`، `Integrity: MATCH` و ذخیره نمودار دندانه-اره‌ای در `cwnd_plot.png` |
| **۴** | **Selective Repeat با به‌هم‌ریختگی** | `send sample.bin SR 0.05 0.0 20 0.2` | بافر شدن بسته‌های خارج از ترتیب (`[REORDER_BUF]`)، بازارسال تکی فقط برای بسته گمشده و `Integrity: MATCH` |
| **۵** | **مقایسه Tahoe و Reno (B3)** | `compare_cc sample.bin` | اجرای هر دو الگوریتم و تولید فایل `tahoe_vs_reno.png` با نمایش تفاوت رفتار در ۳-Dup-ACK |
| **۶** | **مقاومت در برابر قطع گیرنده** | اجرای `send` زمانی که گیرنده بسته است | ۵ تلاش ارسال `SYN` با لاگ `[CONN] ... TIMEOUT -> Aborted.` و ثبت `Status: CONNECTION_ERROR` |
| **۷** | **پایش زنده و رابط گرافیکی (B4)** | اجرای `dashboard` قبل از `send` یا اجرای `ui.GuiApp` | به‌روزرسانی لحظه‌ای `cwnd`، وضعیت، RTT/RTO و Throughput هنگام انتقال فایل |

## ۹. فرآیند توسعه و جدول تقسیم وظایف اعضای تیم

توسعه پروژه به‌صورت مشارکتی با استفاده از **Git** و شاخه‌بندی مجزا برای هر عضو (`main` و شاخه‌های توسعه اختصاصی) انجام شد. قراردادهای پایه در پکیج `model` و اینترفیس‌های کلیدی (`TransferStrategy`، `CongestionController`، `MetricsListener`) در ابتدای کار به‌صورت مشترک طراحی و تثبیت شدند تا توسعه ماژول‌ها به‌موازات هم و بدون تداخل انجام گیرد. یکپارچه‌سازی نهایی، تست سناریوهای خطا و تدوین مستندات به‌صورت تیمی انجام شده است.

| عضو تیم | نام و نام خانوادگی | مسئولیت راهبری ماژول‌ها و قابلیت‌ها | فایل‌های کلیدی تحت مسئولیت |
| :---: | :--- | :--- | :--- |
| **نفر اول** | سحر سادات موسوی | لایه شبکه، قالب بسته و چک‌سام (**M1**)، کانال غیرمطمئن (**M2**)، مدیریت اتصال سه‌مرحله‌ای و چهارمرحله‌ای (**M3**) و کنترل جریان / ZWP (**B1**) | `Packet`, `ChecksumUtil`, `UnreliableChannel`, `ConnectionManager`, `FlowController`, `BoundedReceiveBuffer` |
| **نفر دوم** | راحله واحدی | موتور گیرنده، پروتکل‌های `RAW` و `Stop-and-Wait` (**M4**)، پنجره لغزان `GBN` و تخمینگر `RTT/RTO` (**M5**) و پروتکل `Selective Repeat` به همراه بافر بازچینی (**B2**) | `TransferStrategy`, `RawSender`, `StopAndWaitSender`, `GbnSender`, `SelectiveRepeatSender`, `ReceiverEngine`, `ReorderBuffer`, `RttEstimator` |
| **نفر سوم** | فاطمه افلاکی | کنترل ازدحام `TCP Reno` (**M6**)، مقایسه `Tahoe` و `Reno` (**B3**)، رسم نمودارها، داشبورد زنده و رابط‌های CLI/GUI (**B4**) | `CongestionController`, `TcpRenoController`, `TcpTahoeController`, `CwndPlotter`, `SenderMain`, `ReceiverMain`, `LiveDashboard`, `MetricsListener`, `GuiApp`, `Tap` |
| **مشارکت جمعی** | تمامی اعضای تیم | طراحی قراردادهای `model`، رفع خطاهای یکپارچه‌سازی، اجرای سناریوهای تست شبکه و نگارش مستندات `README.md` | پکیج `model`، فایل‌های تست (`sample.bin`, `gui_sample.bin`) و `README.md` |

</div>
