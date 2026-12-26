<div dir="rtl">

# پروژه <span dir="ltr">Mini-TCP</span>: شبیه‌سازی لایه انتقال مطمئن بر بستر <span dir="ltr">UDP</span> (جاوا)

## ۱. معرفی پروژه و خلاصه عملکرد

پروژه **<span dir="ltr">Mini-TCP</span>** یک پیاده‌سازی آموزشی و مهندسی از مکانیزم‌های اصلی پروتکل **<span dir="ltr">TCP</span>** در لایه کاربرد (بر بستر سوکت‌های **<span dir="ltr">UDP</span>**) با زبان جاوا است. هدف این پروژه، انتقال مطمئن فایل روی یک کانال غیرمطمئن است که به‌صورت نرم‌افزاری خطاهای واقعی شبکه — شامل **از دست رفتن بسته** (<span dir="ltr">Packet Loss</span>)، **خرابی بیتی** (<span dir="ltr">Bit Corruption</span>)، **تأخیر انتشار** (<span dir="ltr">Delay</span>) و **به‌هم‌ریختگی ترتیب بسته‌ها** (<span dir="ltr">Reordering</span>) — را شبیه‌سازی می‌کند.

در این سامانه، فرستنده و گیرنده پیش از انتقال داده یک اتصال رسمی برقرار می‌کنند، فایل را با یکی از ۴ مود انتقال (<code dir="ltr">RAW</code>، <code dir="ltr">STOP_AND_WAIT</code>، <code dir="ltr">GBN</code> یا <code dir="ltr">SR</code>) ارسال می‌کنند، در طول انتقال مکانیزم‌های تخمین <span dir="ltr">RTT/RTO</span>، کنترل جریان (<span dir="ltr">Flow Control</span>) و کنترل ازدحام (<span dir="ltr">TCP Reno / TCP Tahoe</span>) را اعمال می‌کنند، و در پایان با قطع اتصال چهارمرحله‌ای، سلامت فایل دریافتی را با مقایسه هش **<span dir="ltr">SHA-256</span>** تأیید می‌نمایند.

## ۲. قابلیت‌های پیاده‌سازی‌شده

### الف) بخش‌های اجباری (<span dir="ltr">Mandatory</span>)

| کد | قابلیت | خلاصه پیاده‌سازی در پروژه |
| :---: | ---: | ---: |
| **M1** | **قالب بسته و تشخیص خطا** | هدر باینری ۱۷ بایتی در <code dir="ltr">Packet</code> شامل شماره ترتیب، شماره تصدیق، پرچم‌ها، پنجره، طول داده و چک‌سام ۱۶ بیتی اینترنتی در <code dir="ltr">ChecksumUtil</code> (مکمل یک) |
| **M2** | **کانال غیرمطمئن** (<span dir="ltr">Unreliable Channel</span>) | شبیه‌سازی افت بسته، دستکاری بیتی، تأخیر و به‌هم‌ریختگی ترتیب روی <span dir="ltr">UDP</span> در <code dir="ltr">UnreliableChannel</code> بدون اعمال خطا روی بسته‌های کنترلی |
| **M3** | **مدیریت اتصال** (<span dir="ltr">Handshake & Teardown</span>) | برقراری اتصال سه‌مرحله‌ای (<code dir="ltr">SYN → SYN-ACK → ACK</code>) همراه با تبادل متادیتا (<code dir="ltr">META / META-ACK</code>) و قطع اتصال چهارمرحله‌ای (<code dir="ltr">FIN → ACK → REPORT/ACK → FIN → ACK</code>) به همراه فاز واقعی <code dir="ltr">TIME_WAIT</code> در <code dir="ltr">ConnectionManager</code> |
| **M4** | **انتقال پایه و توقف-انتظار** | پیاده‌سازی حالت خام بدون اطمینان (<code dir="ltr">RawSender</code>) جهت مقایسه و پروتکل مطمئن <code dir="ltr">StopAndWaitSender</code> با تایمر و ارسال مجدد |
| **M5** | **پنجره لغزان <span dir="ltr">Go-Back-N</span> و تخمین <span dir="ltr">RTT</span>** | پیاده‌سازی <code dir="ltr">GbnSender</code> با <span dir="ltr">ACK</span> تجمعی، ارسال مجدد سریع پس از ۳ عدد <span dir="ltr">Duplicate ACK</span> و تخمین پویای <code dir="ltr">EstRTT</code>، <code dir="ltr">DevRTT</code> و <code dir="ltr">RTO</code> (الگوریتم <span dir="ltr">Jacobson/Karels</span> با <span dir="ltr">Backoff</span> نمایی) در <code dir="ltr">RttEstimator</code> |
| **M6** | **کنترل ازدحام <span dir="ltr">TCP Reno</span> و نمودارها** | پیاده‌سازی کامل ماشین حالت <code dir="ltr">SLOW_START</code>، <code dir="ltr">CONGESTION_AVOIDANCE</code> و <code dir="ltr">FAST_RECOVERY</code> در <code dir="ltr">TcpRenoController</code> و ذخیره نمودار تحول پنجره (<code dir="ltr">cwnd_plot.png</code>) |

### ب) بخش‌های امتیازی (<span dir="ltr">Bonus</span>)

| کد | قابلیت امتیازی | خلاصه پیاده‌سازی در پروژه |
| :---: | ---: | ---: |
| **B1** | **کنترل جریان** (<span dir="ltr">Flow Control & ZWP</span>) | مدیریت بافر محدود سمت گیرنده در <code dir="ltr">BoundedReceiveBuffer</code> با قابلیت شبیه‌سازی مصرف‌کننده کُند (<code dir="ltr">slowReadDelayMs</code>)، اعلان پویای <code dir="ltr">rwnd</code> در هدر <span dir="ltr">ACK</span>ها و کاوش پنجره صفر (<span dir="ltr">Zero-Window Probing</span> با پرچم <code dir="ltr">FLAG_PROBE</code>) در <code dir="ltr">FlowController</code> |
| **B2** | **پروتکل <span dir="ltr">Selective Repeat (SR)</span>** | نگهداری تایمر مستقل برای هر بسته در <code dir="ltr">SelectiveRepeatSender</code>، ارسال مجدد انتخابی تنها برای بسته منقضی‌شده، و بافر بازچینی بسته‌های خارج از ترتیب در <code dir="ltr">ReorderBuffer</code> |
| **B3** | **مقایسه <span dir="ltr">TCP Tahoe</span> و <span dir="ltr">TCP Reno</span>** | پیاده‌سازی <code dir="ltr">TcpTahoeController</code> (بازگشت به <code dir="ltr">cwnd = 1</code> و <code dir="ltr">SLOW_START</code> در ۳ عدد <span dir="ltr">Dup-ACK</span>)، دستور <code dir="ltr">compare_cc</code> در کنسول و تولید نمودار مقایسه‌ای <code dir="ltr">tahoe_vs_reno.png</code> |
| **B4** | **داشبورد زنده و رابط گرافیکی (<span dir="ltr">GUI</span>)** | پیاده‌سازی پنجره پایش لحظه‌ای <code dir="ltr">LiveDashboard</code> (نمایش زنده <code dir="ltr">cwnd</code>، <code dir="ltr">ssthresh</code>، وضعیت، <span dir="ltr">RTT/RTO</span> و <span dir="ltr">Throughput</span>) و رابط گرافیکی تعاملی <code dir="ltr">GuiApp</code> (با <span dir="ltr">JavaFX</span>) همراه با شنودگر رویداد شبکه <code dir="ltr">Tap</code> برای نمایش تصویری بسته‌ها |

## ۳. ساختار فایل‌ها و معماری پروژه

پروژه با معماری ماژولار در ۵ پکیج مجزا داخل پوشه <code dir="ltr">src/</code> طراحی شده است:

<div dir="ltr">

```text
Mini-TCP/
├── src/
│   ├── model/
│   │   ├── Packet.java
│   │   ├── ChannelConfig.java
│   │   ├── FileMetadata.java
│   │   ├── IntegrityReport.java
│   │   ├── TransferMode.java
│   │   └── TransferStats.java
│   ├── net/
│   │   ├── UnreliableChannel.java
│   │   ├── ChecksumUtil.java
│   │   ├── ConnectionManager.java
│   │   ├── FlowController.java
│   │   ├── BoundedReceiveBuffer.java
│   │   └── Tap.java
│   ├── transport/
│   │   ├── TransferStrategy.java
│   │   ├── RawSender.java
│   │   ├── StopAndWaitSender.java
│   │   ├── GbnSender.java
│   │   ├── SelectiveRepeatSender.java
│   │   ├── ReceiverEngine.java
│   │   ├── ReorderBuffer.java
│   │   └── RttEstimator.java
│   ├── congestion/
│   │   ├── CongestionController.java
│   │   ├── TcpRenoController.java
│   │   ├── TcpTahoeController.java
│   │   └── CwndPlotter.java
│   └── ui/
│       ├── SenderMain.java
│       ├── ReceiverMain.java
│       ├── GuiApp.java
│       ├── LiveDashboard.java
│       ├── MetricsListener.java
│       └── CwndPlotter.java
├── sample.bin
├── gui_sample.bin
├── cwnd_plot.png
├── tahoe_vs_reno.png
├── received_files/
└── README.md
```

</div>

### توضیح پکیج‌ها و فایل‌های کلیدی

| پکیج / مسیر | فایل | شرح وظیفه |
| :---: | :--- | ---: |
| <code dir="ltr">model/</code> | `Packet.java` | ساختار هدر ۱۷ بایتی، پرچم‌ها، سریال‌سازی و <code dir="ltr">DEFAULT_MSS = 500</code> |
| <code dir="ltr">model/</code> | `ChannelConfig.java` | تنظیمات خطاهای کانال (<code dir="ltr">loss, corrupt, delay, reorder</code>) |
| <code dir="ltr">model/</code> | `FileMetadata.java` | متادیتای توافقی (نام فایل، حجم، مود و تأخیر برگشت) |
| <code dir="ltr">model/</code> | `IntegrityReport.java` | گزارش سلامت پایانی گیرنده (بایت دریافتی، بسته‌های گمشده و <span dir="ltr">SHA-256</span>) |
| <code dir="ltr">model/</code> | `TransferMode.java` | تعریف مودهای انتقال: <code dir="ltr">RAW, STOP_AND_WAIT, GBN, SR</code> |
| <code dir="ltr">model/</code> | `TransferStats.java` | ساختار ذخیره آمار انتقال، <span dir="ltr">Throughput</span>، <span dir="ltr">Goodput</span> و وضعیت سلامت |
| <code dir="ltr">net/</code> | `UnreliableChannel.java` | شبیه‌ساز کانال غیرمطمئن <span dir="ltr">UDP</span> با <code dir="ltr">ScheduledExecutorService</code> |
| <code dir="ltr">net/</code> | `ChecksumUtil.java` | محاسبه و اعتبارسنجی چک‌سام ۱۶ بیتی (<span dir="ltr">One's Complement</span>) |
| <code dir="ltr">net/</code> | `ConnectionManager.java` | مدیریت <span dir="ltr">Handshake</span> سه‌مرحله‌ای، <span dir="ltr">Teardown</span> چهارمرحله‌ای و <code dir="ltr">TIME_WAIT</code> |
| <code dir="ltr">net/</code> | `FlowController.java` | تنظیم پنجره فرستنده بر اساس <code dir="ltr">rwnd</code> و اجرای <span dir="ltr">Zero-Window Probe</span> |
| <code dir="ltr">net/</code> | `BoundedReceiveBuffer.java` | بافر محدود و <span dir="ltr">Thread-Safe</span> گیرنده برای کنترل جریان |
| <code dir="ltr">net/</code> | `Tap.java` | رابط ثبت و ارسال رویدادهای لحظه‌ای بسته‌ها برای مصورسازی <span dir="ltr">GUI</span> |
| <code dir="ltr">transport/</code> | `TransferStrategy.java` | اینترفیس مشترک همه الگوریتم‌های ارسال |
| <code dir="ltr">transport/</code> | `RawSender.java` | ارسال خام روی <span dir="ltr">UDP</span> بدون تصدیق و بازارسال |
| <code dir="ltr">transport/</code> | `StopAndWaitSender.java` | ارسال توقف-انتظار با تایم‌اوت پویا |
| <code dir="ltr">transport/</code> | `GbnSender.java` | ارسال <span dir="ltr">Go-Back-N</span> با <span dir="ltr">Fast Retransmit</span> و کنترل ازدحام/جریان |
| <code dir="ltr">transport/</code> | `SelectiveRepeatSender.java` | ارسال <span dir="ltr">Selective Repeat</span> با تایمر مجزا برای هر بسته |
| <code dir="ltr">transport/</code> | `ReceiverEngine.java` | موتور دریافت فایل در هر ۴ مود و محاسبه <span dir="ltr">SHA-256</span> |
| <code dir="ltr">transport/</code> | `ReorderBuffer.java` | بافر نگهداری و تحویل پیوسته بسته‌های خارج از ترتیب در <span dir="ltr">SR</span> |
| <code dir="ltr">transport/</code> | `RttEstimator.java` | تخمینگر <span dir="ltr">EWMA</span> برای <code dir="ltr">EstRTT</code>، <code dir="ltr">DevRTT</code> و <code dir="ltr">RTO</code> با <span dir="ltr">Exponential Backoff</span> |
| <code dir="ltr">congestion/</code> | `CongestionController.java` | اینترفیس ماشین حالت کنترل ازدحام و تاریخچه <code dir="ltr">CwndSample</code> |
| <code dir="ltr">congestion/</code> | `TcpRenoController.java` | پیاده‌سازی <span dir="ltr">TCP Reno</span> (<span dir="ltr">Slow Start, CA, Fast Recovery</span>) |
| <code dir="ltr">congestion/</code> | `TcpTahoeController.java` | پیاده‌سازی <span dir="ltr">TCP Tahoe</span> (بازگشت به <span dir="ltr">Slow Start</span> در ۳ عدد <span dir="ltr">Dup-ACK</span>) |
| <code dir="ltr">congestion/</code> | `CwndPlotter.java` | رسم نمودار <code dir="ltr">cwnd/ssthresh</code> از روی لیست <code dir="ltr">CwndSample</code> |
| <code dir="ltr">ui/</code> | `SenderMain.java` | ترمینال تعاملی فرستنده و اجرای دستورات |
| <code dir="ltr">ui/</code> | `ReceiverMain.java` | سرور گیرنده و ذخیره‌سازی فایل‌ها در پوشه <code dir="ltr">received_files/</code> |
| <code dir="ltr">ui/</code> | `GuiApp.java` | اپلیکیشن گرافیکی کامل برای شبیه‌سازی و تست تصویری |
| <code dir="ltr">ui/</code> | `LiveDashboard.java` | پنجره نمایش لحظه‌ای متریک‌های انتقال |
| <code dir="ltr">ui/</code> | `MetricsListener.java` | اینترفیس شنود رویدادهای <code dir="ltr">cwnd</code>، <span dir="ltr">RTT</span> و <span dir="ltr">Throughput</span> |
| <code dir="ltr">ui/</code> | `CwndPlotter.java` | ذخیره نمودار <code dir="ltr">cwnd_plot.png</code> و نمودار مقایسه‌ای <code dir="ltr">tahoe_vs_reno.png</code> |
| ریشه پروژه | `sample.bin` و `gui_sample.bin` | فایل‌های نمونه برای تست <span dir="ltr">CLI</span> (۵۱۲ کیلوبایت) و تست <span dir="ltr">GUI</span> (۵۰۰ کیلوبایت) |
| ریشه پروژه | `cwnd_plot.png` و `tahoe_vs_reno.png` | نمونه خروجی نمودار پنجره ازدحام و نمودار مقایسه <span dir="ltr">Reno</span> و <span dir="ltr">Tahoe</span> |
| ریشه پروژه | `received_files/` | پوشه ذخیره فایل‌های دریافتی توسط گیرنده |

## ۴. ساختار بسته (<code dir="ltr">Packet</code>) و پروتکل کنترلی

هر بسته <span dir="ltr">Mini-TCP</span> شامل یک **هدر ۱۷ بایتی** با ترتیب بایتی <span dir="ltr">Big-Endian</span> و بخش داده (<code dir="ltr">payload</code> با پیش‌فرض <code dir="ltr">DEFAULT_MSS = 500</code> بایت) است:

| بایت‌ها | طول | فیلد | توضیح |
| :---: | :---: | :--- | ---: |
| <code dir="ltr">0..3</code> | ۴ بایت | `seqNum` | شماره ترتیب بسته (<code dir="ltr">int</code>) |
| <code dir="ltr">4..7</code> | ۴ بایت | `ackNum` | شماره تصدیق (<code dir="ltr">int</code>) |
| <code dir="ltr">8</code> | ۱ بایت | `flags` | بیت‌ماسک پرچم‌ها: <code dir="ltr">SYN(0x01)</code>، <code dir="ltr">ACK(0x02)</code>، <code dir="ltr">FIN(0x04)</code>، <code dir="ltr">DATA(0x08)</code>، <code dir="ltr">META(0x10)</code>، <code dir="ltr">REPORT(0x20)</code>، <code dir="ltr">PROBE(0x40)</code> |
| <code dir="ltr">9..12</code> | ۴ بایت | `window` | اندازه پنجره آزاد گیرنده (<code dir="ltr">rwnd</code> بر حسب بایت) |
| <code dir="ltr">13..14</code> | ۲ بایت | `payloadLength` | طول بخش داده به بایت (<code dir="ltr">uint16</code>) |
| <code dir="ltr">15..16</code> | ۲ بایت | `checksum` | چک‌سام ۱۶ بیتی اینترنتی روی کل هدر و داده |

## ۵. پیش‌نیازها و پیکربندی

- **نسخه جاوا (<span dir="ltr">SDK</span>):** استفاده از **<span dir="ltr">JDK 23</span>** (یا نسخه سازگار با <span dir="ltr">JavaFX 23</span>) به دلیل بهره‌گیری از <code dir="ltr">record</code>، عبارت‌های <span dir="ltr">Switch Expressions</span>، کلاس <code dir="ltr">java.util.HexFormat</code> و کتابخانه **<span dir="ltr">JavaFX</span>**.
- **وابستگی رابط گرافیکی:** کتابخانه **<span dir="ltr">JavaFX SDK 23</span>** (صرفاً برای اجرای نسخه گرافیکی <code dir="ltr">GuiApp</code>؛ سایر بخش‌های شبکه‌سازی، <span dir="ltr">CLI</span> و رسم نمودار <span dir="ltr">PNG</span> تنها با کتابخانه استاندارد جاوا پیاده‌سازی شده‌اند).
- **پیکربندی پارامترهای کانال:** پارامترهای کانال غیرمطمئن (<code dir="ltr">lossRate</code>، <code dir="ltr">corruptRate</code>، <code dir="ltr">delayMs</code> و <code dir="ltr">reorderRate</code>) در کلاس <code dir="ltr">ChannelConfig</code> اعتبارسنجی می‌شوند (بازه <code dir="ltr">[0.0, 1.0]</code> برای نرخ خطاها و مقدار <code dir="ltr">&gt;= 0</code> برای تأخیر) و به‌صورت پویا از طریق آرگومان‌های دستور <code dir="ltr">send</code> در کنسول <code dir="ltr">SenderMain</code> یا کنترل‌های رابط گرافیکی <code dir="ltr">GuiApp</code> تنظیم می‌شوند.

## ۶. راهنمای گام‌به‌گام کامپایل و اجرا

### مرحله ۱: کامپایل کل پروژه

در ریشه پوشه <code dir="ltr">Mini-TCP</code> (در <span dir="ltr">PowerShell</span>، <span dir="ltr">CMD</span> یا ترمینال لینوکس/<span dir="ltr">WSL</span>) دستور زیر را اجرا کنید (در صورت استفاده از <span dir="ltr">JavaFX SDK</span> مجزا، مسیر پوشه <code dir="ltr">lib</code> آن را با <code dir="ltr">--module-path</code> مشخص کنید):

<div dir="ltr">

```bash
javac --module-path /path/to/javafx-sdk-23/lib --add-modules javafx.controls,javafx.fxml -d out src/model/*.java src/net/*.java src/congestion/*.java src/transport/*.java src/ui/*.java
```

</div>

*(اگر از <span dir="ltr">JDK</span> دارای <span dir="ltr">JavaFX</span> یکپارچه یا محیط <span dir="ltr">IntelliJ IDEA</span> با <span dir="ltr">SDK 23</span> تنظیم‌شده استفاده می‌کنید، بدون نیاز به <code dir="ltr">--module-path</code> مستقیم کامپایل و اجرا می‌شود.)*

### مرحله ۲: اجرا در حالت ترمینال (<span dir="ltr">CLI</span>)

**ترمینال اول — اجرای گیرنده (<code dir="ltr">ReceiverMain</code>):**

<div dir="ltr">

```bash
java -cp out ui.ReceiverMain
```

</div>

*(پورت پیش‌فرض گیرنده در کنسول چاپ می‌شود و فایل‌های دریافتی در پوشه <code dir="ltr">received_files/</code> ذخیره می‌گردند.)*

**ترمینال دوم — اجرای فرستنده (<code dir="ltr">SenderMain</code>):**

<div dir="ltr">

```bash
java -cp out ui.SenderMain 127.0.0.1 <RECEIVER_PORT>
```

</div>

*(به‌جای <code dir="ltr">&lt;RECEIVER_PORT&gt;</code> همان پورتی را وارد کنید که <code dir="ltr">ReceiverMain</code> روی آن در حال گوش دادن است؛ مثلاً <code dir="ltr">9000</code> یا <code dir="ltr">9876</code>.)*

### مرحله ۳: اجرا در حالت رابط گرافیکی (<span dir="ltr">GUI</span>)

برای اجرای نسخه گرافیکی تعاملی با نمایش زنده بسته‌ها و نمودارها:

<div dir="ltr">

```bash
java --module-path /path/to/javafx-sdk-23/lib --add-modules javafx.controls,javafx.fxml -cp out ui.GuiApp
```

</div>

## ۷. راهنمای دستورات کنسول (<code dir="ltr">SenderMain</code>)

پس از اجرای <code dir="ltr">SenderMain</code>، دستورات زیر در خط فرمان تعاملی (<code dir="ltr">&gt;</code>) در دسترس هستند:

| دستور | توضیح | مثال |
| :--- | ---: | :--- |
| `send <file> [<mode> <loss> <corrupt> <delay_ms> <reorder>]` | ارسال فایل با مود و پارامترهای کانال مشخص و چاپ جدول آمار و وضعیت سلامت | `send sample.bin GBN 0.05 0.02 20 0` |
| `mode <RAW\|SAW\|GBN\|SR>` | تنظیم مود پیش‌فرض انتقال برای دستورهای بعدی | `mode SR` |
| `cwnd <RENO\|TAHOE>` | انتخاب الگوریتم کنترل ازدحام فعال | `cwnd RENO` |
| `plot` | ذخیره نمودار تحول <code dir="ltr">cwnd</code> و <code dir="ltr">ssthresh</code> آخرین انتقال در <code dir="ltr">cwnd_plot.png</code> | `plot` |
| `compare_cc <file>` | اجرای پیاپی انتقال با <span dir="ltr">Reno</span> و <span dir="ltr">Tahoe</span> تحت شرایط یکسان و ذخیره نمودار <code dir="ltr">tahoe_vs_reno.png</code> | `compare_cc sample.bin` |
| `dashboard` | باز کردن پنجره <code dir="ltr">LiveDashboard</code> برای مشاهده لحظه‌ای متریک‌ها | `dashboard` |
| `sha <file>` | محاسبه و نمایش هش <span dir="ltr">SHA-256</span> یک فایل محلی | `sha sample.bin` |
| `help` | نمایش راهنمای دستورات | `help` |
| `exit` / `quit` | خروج از برنامه فرستنده | `exit` |

### ساختار خروجی آمار انتقال

در پایان هر دستور <code dir="ltr">send</code>، بلوک خلاصه آمار شامل فیلدهای زیر چاپ می‌شود:

- **مشخصات و وضعیت انتقال:** <code dir="ltr">Mode</code>، نام فایل (<code dir="ltr">File</code>) و وضعیت نهایی (<code dir="ltr">Status: OK / CONNECTION_ERROR / INVALID_INPUT</code>)
- **آمار بسته‌ها و خطاها:** تعداد کل بسته‌های ارسالی، <code dir="ltr">Retransmissions</code>، <code dir="ltr">FastRtx</code> و <code dir="ltr">Timeouts</code>
- **کارایی و زمان‌بندی:** <code dir="ltr">Completion Time</code>، <code dir="ltr">Throughput</code>، <code dir="ltr">Goodput</code> و مقادیر نهایی <code dir="ltr">EstRTT / RTO</code>
- **تطبیق سلامت فایل:** نتیجه مقایسه هش به صورت <code dir="ltr">Integrity: MATCH / MISMATCH / NONE</code>

## ۸. سناریوهای تست پیشنهادی برای ارزیابی

| شماره | سناریو و هدف تست | دستور پیشنهادی در <code dir="ltr">SenderMain</code> | خروجی مورد انتظار |
| :---: | ---: | :--- | ---: |
| **۱** | **خط پایه بدون اطمینان (<code dir="ltr">RAW</code>)** | `send sample.bin RAW 0.1 0.05 10 0` | انتقال سریع بدون بازارسال، مشاهده بسته‌های گمشده و نتیجه <code dir="ltr">Integrity: MISMATCH</code> |
| **۲** | **توقف و انتظار (<span dir="ltr">Stop-and-Wait</span>)** | `send sample.bin SAW 0.05 0.05 20 0` | کشف خرابی چک‌سام، بازارسال پس از <span dir="ltr">Timeout</span>، محاسبه <span dir="ltr">RTT/RTO</span> و <code dir="ltr">Integrity: MATCH</code> |
| **۳** | **پروتکل <span dir="ltr">Go-Back-N</span> و کنترل ازدحام <span dir="ltr">Reno</span>** | `send sample.bin GBN 0.05 0.02 20 0` سپس `plot` | مشاهده لاگ‌های <code dir="ltr">[RTX_FAST]</code> و <code dir="ltr">[TIMEOUT]</code>، نتیجه <code dir="ltr">Integrity: MATCH</code> و ذخیره نمودار دندانه-اره‌ای در <code dir="ltr">cwnd_plot.png</code> |
| **۴** | **پروتکل <span dir="ltr">Selective Repeat</span> با به‌هم‌ریختگی** | `send sample.bin SR 0.05 0.0 20 0.2` | بافر شدن بسته‌های خارج از ترتیب (<code dir="ltr">[REORDER_BUF]</code>)، بازارسال تکی فقط برای بسته گمشده و <code dir="ltr">Integrity: MATCH</code> |
| **۵** | **مقایسه <span dir="ltr">Tahoe</span> و <span dir="ltr">Reno</span> (**B3**)** | `compare_cc sample.bin` | اجرای هر دو الگوریتم و تولید فایل <code dir="ltr">tahoe_vs_reno.png</code> با نمایش تفاوت رفتار در <span dir="ltr">3-Dup-ACK</span> |
| **۶** | **مقاومت در برابر قطع گیرنده** | اجرای `send` زمانی که گیرنده بسته است | ۵ تلاش ارسال <code dir="ltr">SYN</code> با لاگ <code dir="ltr">[CONN] ... TIMEOUT -&gt; Aborted.</code> و ثبت <code dir="ltr">Status: CONNECTION_ERROR</code> |
| **۷** | **پایش زنده و رابط گرافیکی (**B4**)** | اجرای `dashboard` قبل از `send` یا اجرای `ui.GuiApp` | به‌روزرسانی لحظه‌ای <code dir="ltr">cwnd</code>، وضعیت، <span dir="ltr">RTT/RTO</span> و <span dir="ltr">Throughput</span> هنگام انتقال فایل |

## ۹. فرآیند توسعه و جدول تقسیم وظایف اعضای تیم

توسعه پروژه به‌صورت مشارکتی با استفاده از **<span dir="ltr">Git</span>** و شاخه‌بندی مجزا برای هر عضو (شاخه <code dir="ltr">main</code> و شاخه‌های توسعه اختصاصی) انجام شد. قراردادهای پایه در پکیج <code dir="ltr">model</code> و اینترفیس‌های کلیدی (<code dir="ltr">TransferStrategy</code>، <code dir="ltr">CongestionController</code>، <code dir="ltr">MetricsListener</code>) در ابتدای کار به‌صورت مشترک طراحی و تثبیت شدند تا توسعه ماژول‌ها به‌موازات هم و بدون تداخل انجام گیرد. یکپارچه‌سازی نهایی، تست سناریوهای خطا و تدوین مستندات به‌صورت تیمی انجام شده است.

| عضو تیم | نام و نام خانوادگی | مسئولیت راهبری ماژول‌ها و قابلیت‌ها | فایل‌های کلیدی تحت مسئولیت |
| :---: | ---: | ---: | :--- |
| **نفر اول** | سحر سادات موسوی | لایه شبکه، قالب بسته و چک‌سام (**M1**)، کانال غیرمطمئن (**M2**)، مدیریت اتصال سه‌مرحله‌ای و چهارمرحله‌ای (**M3**) و کنترل جریان / <span dir="ltr">ZWP</span> (**B1**) | `Packet`, `ChecksumUtil`, `UnreliableChannel`, `ConnectionManager`, `FlowController`, `BoundedReceiveBuffer` |
| **نفر دوم** | راحله واحدی | موتور گیرنده، پروتکل‌های <code dir="ltr">RAW</code> و <span dir="ltr">Stop-and-Wait</span> (**M4**)، پنجره لغزان <code dir="ltr">GBN</code> و تخمینگر <span dir="ltr">RTT/RTO</span> (**M5**)، پروتکل <span dir="ltr">Selective Repeat</span> به همراه بافر بازچینی (**B2**) و داشبورد زنده و رابط گرافیکی (**B4**) | `TransferStrategy`, `RawSender`, `StopAndWaitSender`, `GbnSender`, `SelectiveRepeatSender`, `ReceiverEngine`, `ReorderBuffer`, `RttEstimator`, `LiveDashboard`, `GuiApp`, `Tap` |
| **نفر سوم** | فاطمه افلاکی | کنترل ازدحام <span dir="ltr">TCP Reno</span> (**M6**)، مقایسه <span dir="ltr">Tahoe</span> و <span dir="ltr">Reno</span> (**B3**)، رسم نمودارها و رابط کاربری متنی (<span dir="ltr">CLI</span>) | `CongestionController`, `TcpRenoController`, `TcpTahoeController`, `CwndPlotter`, `SenderMain`, `ReceiverMain`, `MetricsListener` |
| **مشارکت جمعی** | تمامی اعضای تیم | طراحی قراردادهای <code dir="ltr">model</code>، رفع خطاهای یکپارچه‌سازی، اجرای سناریوهای تست شبکه و نگارش مستندات <code dir="ltr">README.md</code> | `model/*`, `sample.bin`, `gui_sample.bin`, `README.md` |

</div>
