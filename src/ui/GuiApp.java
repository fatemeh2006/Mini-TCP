package ui;

import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.*;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import net.Tap;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public class GuiApp extends Application {
    private static final double FLIGHT = 1.4, GAP = 0.22;
    private static final class Fly { Tap.Ev e; double born; String text; int rel; boolean up; }

    private final Queue<Tap.Ev> queue = new ConcurrentLinkedQueue<>();
    private final List<Fly> flying = new ArrayList<>();
    private final Set<Integer> sent = new HashSet<>(), resent = new HashSet<>(), got = new HashSet<>(), acked = new HashSet<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
    private final Canvas canvas = new Canvas(1100, 360);
    private final TextArea log = new TextArea();
    private final LineChart<Number, Number> chart = new LineChart<>(new NumberAxis(), new NumberAxis());
    private XYChart.Series<Number, Number> cw, ss;
    private final ComboBox<String> mode = new ComboBox<>();
    private final Slider loss = slider(0, 0.3, 0.05), corrupt = slider(0, 0.3, 0), delay = slider(0, 100, 20),
            reorder = slider(0, 0.3, 0), speed = slider(0.2, 8, 1);
    private final Spinner<Integer> size = new Spinner<>(1, 500, 40);
    private final CheckBox off = new CheckBox("گیرنده خاموش"), pause = new CheckBox("توقف");
    private final Label status = new Label("آماده");
    private double clock, lastSpawn = -9;
    private boolean lastUp;
    private int isn, run, sample;

    private static Slider slider(double min, double max, double v) {
        Slider s = new Slider(min, max, v);
        s.setPrefWidth(125);
        s.setStyle("-fx-control-inner-background: #243b65; -fx-accent: #398cff;");
        return s;
    }

    private static HBox labeled(String name, Slider s) {
        Label value = new Label();
        value.setStyle("-fx-text-fill: #e5edff; -fx-font-size: 11px; -fx-font-weight: bold;");
        value.textProperty().bind(s.valueProperty().asString(s.getMax() > 10 ? "%.0f" : "%.2f"));
        value.setMinWidth(32);
        Label title = new Label(name);
        title.setStyle("-fx-text-fill: #b6c6e4; -fx-font-size: 11px;");
        return new HBox(5, title, s, value);
    }

    @Override
    public void start(Stage stage) {
        Locale.setDefault(Locale.US);
        tee();
        Tap.listener = queue::add;
        Thread receiver = new Thread(() -> ReceiverMain.main(new String[0]));
        receiver.setDaemon(true);
        receiver.start();

        mode.getItems().addAll("raw", "stop_and_wait", "gbn", "sr");
        mode.setValue("gbn");
        ComboBox<String> scenario = new ComboBox<>();
        scenario.setPromptText("سناریوی تست");
        scenario.getItems().addAll("T1 raw 0.1 0 0 0", "T2 gbn 0 0 0 0", "T3 stop_and_wait 0.1 0 10 0",
                "T4 stop_and_wait 0 0.1 10 0", "T5 gbn 0.05 0 20 0", "T6 gbn 0 0 10 0.1", "T7 gbn 0.05 0 15 0");
        scenario.setOnAction(a -> {
            String[] p = scenario.getValue().split(" ");
            mode.setValue(p[1]);
            loss.setValue(Double.parseDouble(p[2]));
            corrupt.setValue(Double.parseDouble(p[3]));
            delay.setValue(Double.parseDouble(p[4]));
            reorder.setValue(Double.parseDouble(p[5]));
        });

        Button send = new Button("▶  ارسال");
        Button compare = new Button("مقایسه Reno / Tahoe");
        Button plot = new Button("ذخیره نمودار");
        Button step = new Button("یک گام");
        SenderMain[] last = {null};
        send.setOnAction(a -> launch(last, false, send, compare));
        compare.setOnAction(a -> launch(last, true, send, compare));
        step.setOnAction(a -> { pause.setSelected(true); clock += GAP; });
        plot.setOnAction(a -> {
            if (last[0] == null || !send.isDisable() && last[0].cwndHistory.isEmpty()) return;
            try {
                CwndPlotter.saveCwndChart(new ArrayList<>(last[0].cwndHistory), Paths.get("cwnd_plot.png"));
                log.appendText("Saved cwnd_plot.png\n");
            } catch (Exception ex) {
                log.appendText("Plot failed: " + ex.getMessage() + "\n");
            }
        });

        styleCombo(mode);
        styleCombo(scenario);
        styleButton(send, true);
        styleButton(compare, false);
        styleButton(plot, false);
        styleButton(step, false);
        size.setEditable(true);
        size.setPrefWidth(90);
        size.setStyle(controlStyle());
        off.setStyle(checkStyle());
        pause.setStyle(checkStyle());

        FlowPane firstRow = new FlowPane(12, 10,
                field("روش انتقال", mode), field("سناریوی آزمایش", scenario),
                field("حجم فایل (KB)", size),
                field("احتمال اتلاف", labeledValue(loss)),
                field("احتمال خرابی", labeledValue(corrupt)));
        FlowPane secondRow = new FlowPane(12, 10,
                field("تأخیر (ms)", labeledValue(delay)),
                field("جابه‌جایی بسته", labeledValue(reorder)),
                field("سرعت نمایش", labeledValue(speed)),
                field("وضعیت گیرنده", off),
                field("کنترل اجرا", pause),
                send, compare, step, plot);
        VBox controls = new VBox(12, firstRow, secondRow);
        controls.setPadding(new Insets(18));
        controls.setStyle(cardStyle());

        canvas.setWidth(1320);
        canvas.setHeight(270);
        canvas.setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
        StackPane canvasWrap = new StackPane(canvas);
        canvasWrap.setPadding(new Insets(8));
        canvasWrap.setStyle(cardStyle());

        chart.setAnimated(false);
        chart.setCreateSymbols(false);
        chart.setLegendVisible(true);
        chart.setTitle("روند پنجره ازدحام و آستانه");
        chart.setPrefSize(600, 250);
        chart.setMinHeight(230);
        chart.setStyle("-fx-background-color: transparent; -fx-text-fill: #dce7ff;");
        log.setEditable(false);
        log.setWrapText(false);
        log.setPrefRowCount(13);
        log.setStyle("-fx-control-inner-background: #0c1730; -fx-background-color: #0c1730; "
                + "-fx-text-fill: #dce7ff; -fx-highlight-fill: #315fae; -fx-highlight-text-fill: white; "
                + "-fx-font-family: 'Consolas'; -fx-font-size: 12px; -fx-background-radius: 12;");

        VBox chartCard = new VBox(10, sectionTitle("▥", "نمودار عملکرد"), chart);
        chartCard.setPadding(new Insets(16));
        chartCard.setStyle(cardStyle());
        VBox logCard = new VBox(10, sectionTitle("☷", "گزارش رویدادها"), log);
        logCard.setPadding(new Insets(16));
        logCard.setStyle(cardStyle());
        HBox.setHgrow(chartCard, Priority.ALWAYS);
        HBox.setHgrow(logCard, Priority.ALWAYS);
        HBox bottom = new HBox(14, chartCard, logCard);
        bottom.setAlignment(Pos.CENTER);
        bottom.setFillHeight(true);

        Label appTitle = new Label("Mini-TCP");
        appTitle.setStyle("-fx-font-size: 25px; -fx-font-weight: bold; -fx-text-fill: #f3f6ff;");
        Label subtitle = new Label("محیط تعاملی شبیه‌سازی و تحلیل پروتکل TCP");
        subtitle.setStyle("-fx-font-size: 12px; -fx-text-fill: #91a5ca;");
        VBox heading = new VBox(4, appTitle, subtitle);
        Label statusCaption = new Label("وضعیت شبیه‌سازی");
        statusCaption.setStyle("-fx-text-fill: #8ea5cf; -fx-font-size: 11px;");
        status.setStyle("-fx-text-fill: #74e2b2; -fx-font-size: 13px; -fx-font-weight: bold;");
        VBox statusBox = new VBox(3, statusCaption, status);
        statusBox.setAlignment(Pos.CENTER_RIGHT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(16, heading, spacer, statusBox);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 6, 12, 6));

        Label controlsTitle = sectionTitle("⚙", "تنظیمات آزمایش");
        Label simTitle = sectionTitle("⇄", "نمایش زنده ارتباط");
        VBox root = new VBox(14, header, controlsTitle, controls, simTitle, canvasWrap, bottom);
        root.setPadding(new Insets(20));
        root.setNodeOrientation(javafx.geometry.NodeOrientation.RIGHT_TO_LEFT);
        root.setStyle("-fx-background-color: linear-gradient(to bottom right, #081329, #101f3e 55%, #111a35);");
        VBox.setVgrow(bottom, Priority.ALWAYS);

        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #081329; -fx-background-color: #081329;");
        canvas.widthProperty().bind(javafx.beans.binding.Bindings.max(800, scroll.widthProperty().subtract(75)));
        var screen = javafx.stage.Screen.getPrimary().getVisualBounds();
        Scene scene = new Scene(scroll, Math.min(1460, screen.getWidth() - 20), Math.min(960, screen.getHeight() - 50));
        stage.setScene(scene);
        stage.setTitle("Mini-TCP | TCP Network Simulator");
        stage.setMinWidth(700);
        stage.setMinHeight(450);
        stage.show();

        new AnimationTimer() {
            long prev;
            public void handle(long now) {
                if (prev != 0 && !pause.isSelected()) clock += Math.min(0.05, (now - prev) / 1e9) * speed.getValue();
                prev = now;
                consume();
                draw();
            }
        }.start();
        if (getParameters().getRaw().contains("--auto")) send.fire();
    }

    private static String cardStyle() {
        return "-fx-background-color: linear-gradient(to bottom right, #17294b, #101d38);"
                + "-fx-background-radius: 18; -fx-border-color: #2a416d; -fx-border-radius: 18;"
                + "-fx-border-width: 1.2; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.22), 18, 0.15, 0, 5);";
    }

    private static String controlStyle() {
        return "-fx-background-color: #0d1b36; -fx-text-fill: #e8efff; -fx-background-radius: 9;"
                + "-fx-border-color: #344d7d; -fx-border-radius: 9; -fx-padding: 7 10;";
    }

    private static String checkStyle() {
        return "-fx-text-fill: #dce7ff; -fx-font-size: 12px;";
    }

    private static void styleCombo(ComboBox<String> combo) {
        combo.setStyle(controlStyle());
        combo.setPrefWidth(165);
    }

    private static void styleButton(Button button, boolean primary) {
        String bg = primary ? "#1769d2" : "#263d68";
        String border = primary ? "#4a9aff" : "#3c5686";
        button.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: white; -fx-font-weight: bold;"
                + "-fx-background-radius: 10; -fx-border-radius: 10; -fx-border-color: " + border
                + "; -fx-padding: 9 15; -fx-cursor: hand;");
        button.setMinHeight(36);
    }

    private static Label sectionTitle(String symbol, String title) {
        Label label = new Label(symbol + "   " + title);
        label.setStyle("-fx-text-fill: #f0f4ff; -fx-font-size: 15px; -fx-font-weight: bold;");
        return label;
    }

    private static VBox field(String name, Node control) {
        Label label = new Label(name);
        label.setStyle("-fx-text-fill: #91a8d0; -fx-font-size: 11px;");
        VBox box = new VBox(6, label, control);
        box.setAlignment(Pos.CENTER_RIGHT);
        box.setPadding(new Insets(2, 3, 2, 3));
        return box;
    }

    private static HBox labeledValue(Slider slider) {
        HBox row = labeled("", slider);
        row.setAlignment(Pos.CENTER);
        return row;
    }

    private void launch(SenderMain[] last, boolean compare, Button... buttons) {
        queue.clear(); flying.clear(); log.clear(); chart.getData().clear();
        run = 0; cw = null; lastSpawn = -9; pause.setSelected(false);
        for (Button b : buttons) b.setDisable(true);
        SenderMain sender = new SenderMain("127.0.0.1", off.isSelected() ? 9999 : 9000);
        last[0] = sender;
        int bytes = size.getValue() * 1000, d = (int) delay.getValue();
        String l = String.format("%.2f", loss.getValue()), c = String.format("%.2f", corrupt.getValue()),
                r = String.format("%.2f", reorder.getValue()), m = mode.getValue();
        worker.submit(() -> {
            try {
                byte[] data = new byte[bytes];
                new Random(1).nextBytes(data);
                Files.write(Paths.get("gui_sample.bin"), data);
                if (compare) sender.handleCompareCc(new String[]{"compare_cc", "gui_sample.bin", l, "" + d});
                else sender.handleSend(new String[]{"send", "gui_sample.bin", m, l, c, "" + d, r});
            } catch (Exception ex) {
                System.out.println("Error: " + ex.getMessage());
            } finally {
                javafx.application.Platform.runLater(() -> { for (Button b : buttons) b.setDisable(false); });
            }
        });
    }
    private void tee() {
        PrintStream console = System.out;
        OutputStream os = new OutputStream() {
            private final ByteArrayOutputStream line = new ByteArrayOutputStream();
            @Override
            public synchronized void write(int b) {
                console.write(b);
                if (b != '\n') { line.write(b); return; }
                queue.add(new Tap.Ev(false, 0, 0, 0, 0, 0, 0, 0, line.toString(StandardCharsets.UTF_8)));
                line.reset();
            }
        };
        System.setOut(new PrintStream(os, true, StandardCharsets.UTF_8));
    }

    private void consume() {
        flying.removeIf(f -> {
            if (clock - f.born < FLIGHT * (f.e.fate() == 1 ? 0.6 : 1)) return false;
            if (f.e.fate() != 1 && f.e.fate() != 2) {
                if (f.e.data()) got.add(f.rel);
                else if (f.up && f.text.startsWith("ACK ")) {
                    if (mode.getValue().equals("sr")) acked.add(f.rel);
                    else for (int i = 1; i < f.rel; i++) acked.add(i);
                }
            }
            return true;
        });
        for (int n = 0; n < 500 && !queue.isEmpty(); n++) {
            Tap.Ev e = queue.peek();
            if (e.log() != null) log.appendText(e.log() + "\n");
            else if (e.port() == 0) point(e);
            else {
                boolean up = e.port() == 9000;
                if (clock - lastSpawn < (up == lastUp ? GAP : FLIGHT)) return;
                spawn(e, up);
                lastSpawn = clock;
                lastUp = up;
                queue.poll();
                return;
            }
            queue.poll();
        }
    }

    private void spawn(Tap.Ev e, boolean up) {
        if (e.flags() == 1) {
            isn = e.seq();
            sent.clear(); resent.clear(); got.clear(); acked.clear();
            run++;
            cw = null;
        }
        Fly f = new Fly();
        f.e = e; f.up = up; f.born = clock;
        f.rel = (up ? e.ack() : e.seq()) - isn;
        if (e.data()) {
            if (!sent.add(f.rel)) resent.add(f.rel);
            f.text = "#" + f.rel;
        } else {
            f.text = switch (e.flags()) {
                case 1 -> "SYN";
                case 3 -> "SYN-ACK";
                case 2 -> up && !got.isEmpty() && f.rel <= size.getValue() + 1 ? "ACK " + f.rel : "ACK";
                case 4 -> "FIN";
                case 6 -> "FIN-ACK";
                default -> "CTL";
            };
        }
        flying.add(f);
    }

    private void point(Tap.Ev e) {
        if (cw == null) {
            cw = new XYChart.Series<>();
            ss = new XYChart.Series<>();
            String tag = run > 1 ? " (" + run + ")" : "";
            cw.setName("cwnd" + tag);
            ss.setName("ssthresh" + tag);
            chart.getData().add(cw);
            chart.getData().add(ss);
            sample = 0;
        }
        cw.getData().add(new XYChart.Data<>(sample, e.cwnd()));
        ss.getData().add(new XYChart.Data<>(sample++, e.ssthresh()));
    }

    private void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double w = canvas.getWidth(), h = canvas.getHeight();
        g.setFill(Color.web("#0b1730"));
        g.setStroke(Color.web("#263e68"));
        g.setLineWidth(1.2);
        g.fillRoundRect(0, 0, w, h, 22, 22);
        g.strokeRoundRect(0.5, 0.5, w - 1, h - 1, 22, 22);
        g.setTextAlign(TextAlignment.CENTER);
        g.setFill(Color.WHITE);
        g.setFont(javafx.scene.text.Font.font("System", javafx.scene.text.FontWeight.BOLD, 14));
        g.fillText("فرستنده  |  SENDER", w / 2, 23);
        g.fillText("گیرنده  |  RECEIVER", w / 2, h - 10);
        int per = 25, total = size.getValue(), top = sent.stream().mapToInt(i -> i).max().orElse(1);
        int first = Math.max(1, Math.min(((top - 1) / (per / 2) - 1) * (per / 2) + 1, total - per + 1));
        double cell = (w - 20) / per;
        for (int i = first; i < first + per && i <= total; i++) {
            double x = 10 + (i - first) * cell;
            box(g, x, 28, cell - 3, acked.contains(i) ? "#1f9d6a" : resent.contains(i) ? "#d98310" : sent.contains(i) ? "#2f6fd6" : "#33445f", "" + i);
            box(g, x, h - 48, cell - 3, got.contains(i) ? "#1f9d6a" : "#33445f", "" + i);
        }
        for (Fly f : flying) {
            double p = Math.min(1, (clock - f.born) / FLIGHT), y = f.up ? h - 80 - p * (h - 150) : 60 + p * (h - 150);
            int slot = Math.floorMod(f.rel - first, per);
            boolean control = f.text.equals("CTL") || !f.e.data() && !f.text.startsWith("ACK ");
            double x = control ? w / 2 - 35 : 10 + slot * cell + (f.up ? 6 : 0);
            boolean dead = f.e.fate() == 1 && p > 0.4;
            String color = dead || f.e.fate() == 2 ? "#d9434f" : f.e.fate() == 3 ? "#c2568f" : control ? "#8558d6"
                    : f.up ? "#1f9d6a" : resent.contains(f.rel) ? "#d98310" : "#2f6fd6";
            box(g, x, y, control ? 70 : cell - 3, color, dead ? "✕ LOSS" : f.e.fate() == 2 ? "✕ " + f.text : f.text);
        }
        status.setText("ارسال‌شده: " + sent.size() + "   ارسال مجدد: " + resent.size() + "   تأییدشده: " + acked.size()
                + "   رویداد در صف نمایش: " + queue.size()
                + "      آبی: داده، نارنجی: مجدد، سبز: ACK، قرمز: اتلاف یا خرابی، صورتی: جابه‌جایی");
    }

    private static void box(GraphicsContext g, double x, double y, double w, String color, String text) {
        g.setFill(Color.web(color));
        g.fillRoundRect(x, y, w, 27, 9, 9);
        g.setFill(Color.WHITE);
        g.setFont(javafx.scene.text.Font.font("System", javafx.scene.text.FontWeight.BOLD, 12));
        g.fillText(text, x + w / 2, y + 18, w - 2);
    }
}
