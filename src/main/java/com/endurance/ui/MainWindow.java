package com.endurance.ui;

import com.endurance.data.GameData;
import com.endurance.model.Car;
import com.endurance.model.Track;
import com.endurance.analysis.RaceReport;
import com.endurance.data.RaceHistory;
import com.endurance.data.RaceSave;
import com.endurance.setup.RaceSetup;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.endurance.model.TireCompound;
import com.endurance.sim.RaceSimulator;
import javafx.animation.FadeTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * 主窗口：标题栏 + 赛道俯视图 + 右侧排名与车况 + 底部控制条与玩家指令条。
 *
 * <p>中央区域是个 StackPane，赛道上可以盖两层东西：
 * 顶部的**事件横幅**（安全车 / 天气突变）和中央的**赛后结算面板**。</p>
 */
public class MainWindow {

    private final BorderPane root = new BorderPane();
    private final TrackView trackView = new TrackView();
    private final RaceMotion raceMotion = new RaceMotion();
    private final StandingsPanel standingsPanel = new StandingsPanel();
    private final CarStatusPanel carStatusPanel = new CarStatusPanel();
    private final PlayerPanel playerPanel;
    /** 右下角天气面板。 */
    private final WeatherPanel weatherPanel;

    private final StackPane centerArea = new StackPane();
    private final VBox toastLayer = new VBox(6);

    /**
     * 开发期快照用：清掉顶部浮动通告。
     *
     * <p>存档/读档/事件通知会盖在赛道图上，截图时把画面糊住。
     * 这里把层清空并把「已播报到第几条」推到最新，避免下一次 refresh 又补回来。</p>
     */
    public void clearToasts() {
        toastLayer.getChildren().clear();
        // 赛道通告是单独一层，不清掉会正好盖在赛道图中央
        majorBanner.setVisible(false);
        majorBanner.setManaged(false);
        if (simulator != null) {
            toastedEvents = simulator.events().size();
        }
    }

    private final VBox resultOverlay = new VBox(10);
    /** 启动时的开始界面：新手指导 / 开始比赛 / 选择分站。 */
    private final VBox startOverlay = new VBox(16);
    /** 新手指导覆盖层（分页）。 */
    private final VBox guideOverlay = new VBox(14);
    private final Label guideTitle = new Label();
    private final Label guideBody = new Label();
    private final Label guideStep = new Label();
    private final Button guidePrev = new Button("上一步");
    private final Button guideNext = new Button("下一步");
    private int guidePage;

    /** 新手指导的每一页：小标题 + 正文。 */
    private record GuidePage(String title, String body) {
    }

    private static final List<GuidePage> GUIDE_PAGES = List.of(
            new GuidePage("你的角色：车队策略师",
                    "整场 6 小时比赛你都不碰方向盘。\n\n"
                            + "每圈只做三件事：\n"
                            + "     • 什么时候进站\n"
                            + "     • 换哪种轮胎配方\n"
                            + "     • 加多少油\n\n"
                            + "这三个决定，决定了你最后站在哪个位置。"),
            new GuidePage("看懂赛场",
                    "左上角：旗语 + 赛事播报\n"
                            + "中间：赛道俯视图（车按真实走线跑）\n"
                            + "右侧：天气、实时排名、车辆状态\n\n"
                            + "提示：点排名表任意一行（或赛道上的车），可以看它的状态。"),
            new GuidePage("天气与安全车",
                    "天气面板显示未来 5 圈的降雨概率。\n"
                            + "半湿 / 大雨时干胎会明显变慢——记得换雨胎。\n\n"
                            + "安全车（FCY）出动时全场减速，此时进站只花 35% 时间，\n"
                            + "是全场最划算的进站窗口。"),
            new GuidePage("下达指令",
                    "底部指令条：\n"
                            + "     • 选轮胎配方（或点「不换胎」只加油）\n"
                            + "     • 拖加油量滑块\n"
                            + "     • 点「本圈进站」\n\n"
                            + "指令下一圈生效。可以点「跳过暖胎圈」直接发车。"),
            new GuidePage("旗语与判罚",
                    "绿旗：正常比赛\n"
                            + "黄旗：禁止超车，超车罚 5 秒\n"
                            + "红旗：比赛暂停 2 圈\n"
                            + "黑白旗：超出赛道限制警告，累犯加罚时\n\n"
                            + "注意右上角排名表的变化。"),
            new GuidePage("赛后与存档",
                    "冲线后点「查看复盘」：\n"
                            + "     • 圈速曲线、胎况曲线\n"
                            + "     • 决策评分 0~100，告诉你哪里亏了\n\n"
                            + "也可以随时「存档」→ 下次「读档」从同一圈继续。\n\n"
                            + "快捷键：空格暂停 / 继续，N 暂停并推进一圈，Ctrl+S 存档。\n"
                            + "输入框、滑块和下拉框中保留原有键盘操作。"));

    /** 左上角赛事播报（旗语下面）。 */
    private final EventFeed eventFeed = new EventFeed();

    /** 左上角旗语指示。 */
    private final HBox flagBadge = new HBox(10);
    private final Region flagBar = new Region();
    private final Label flagName = new Label();
    private final Label flagMeaning = new Label();
    /** 重大事件横幅（安全车 / 撞车 / 红旗）。 */
    /** 暖胎圈覆盖层。 */
    private final VBox formationOverlay = new VBox(10);
    private final ProgressBar formationBar = new ProgressBar(0);
    private final Label formationHint = new Label("赛车正在编队，比赛即将开始");
    private final VBox majorBanner = new VBox(6);
    private final Label majorText = new Label();
    private boolean majorActive;
    private double speedBeforeMajor = 1.0;

    private final Label trackLabel = new Label();
    private final Label lapLabel = new Label();
    private final Label weatherLabel = new Label();
    /** 顶部赛历条：R1~R8，点一下就换站。 */
    private final HBox roundStrip = new HBox(4);
    private final Label safetyCarLabel = new Label("安全车");
    private final Label statusLabel = new Label("准备发车");
    private final ProgressBar raceProgress = new ProgressBar(0);
    private final Button playButton = new Button("暂停");

    /** 原始配置（不含玩家改名），设置改完要拿它重新套用。 */
    private final GameData rawData;
    private GameData data;
    private Track track;
    private RaceSimulator simulator;
    private RaceSession session;
    private RaceSetup.RaceLineup lineup;
    private Integer selectedCarNumber;
    private int toastedEvents;
    private boolean resultShown;

    public MainWindow(GameData data, Track track) {
        this.rawData = data;
        this.data = com.endurance.data.PlayerProfile.load().applyTo(data);
        this.track = track;
        this.playerPanel = new PlayerPanel(this.data);
        this.playerPanel.applyTrackRestrictions(track);
        this.weatherPanel = new WeatherPanel(
                com.endurance.data.WeatherProfile.load());

        root.getStyleClass().add("app-root");
        buildCenter();
        root.setTop(buildHeader());
        root.setCenter(centerArea);
        root.setRight(buildSidebar());
        root.setBottom(buildBottom());
        root.addEventFilter(KeyEvent.KEY_PRESSED, this::handleShortcut);

        standingsPanel.setOnSelect(car -> {
            selectedCarNumber = car.number();
            refresh();
        });
        trackView.setOnCarClick(this::selectCar);

        startRace(track, 20260101L);
        // 启动后先停在开始界面，等玩家看完新手指导或点「直接开始比赛」
        showStartOverlay();
    }

    // ------------------------------------------------------------------
    // 布局
    // ------------------------------------------------------------------

    private void buildCenter() {
        toastLayer.setAlignment(Pos.TOP_CENTER);
        toastLayer.setPadding(new Insets(18));
        toastLayer.setMouseTransparent(true);
        toastLayer.setPickOnBounds(false);

        resultOverlay.setAlignment(Pos.CENTER);
        resultOverlay.getStyleClass().add("result-panel");
        resultOverlay.setVisible(false);
        resultOverlay.setManaged(false);
        StackPane.setAlignment(resultOverlay, Pos.CENTER);

        buildFormationOverlay();
        buildStartOverlay();
        buildGuideOverlay();
        buildFlagBadge();
        buildMajorBanner();
        // 左上角一列：旗语 + 播报，眼睛扫一下就知道战况
        VBox leftColumn = new VBox(10, flagBadge, eventFeed);
        leftColumn.setAlignment(Pos.TOP_LEFT);
        leftColumn.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(leftColumn, Pos.TOP_LEFT);
        StackPane.setMargin(leftColumn, new Insets(16));
        centerArea.getChildren().addAll(trackView, leftColumn, toastLayer, majorBanner,
                formationOverlay, resultOverlay, startOverlay, guideOverlay);
    }

    /** 开始界面：启动后先给玩家两条路——看新手指导，或直接开赛。 */
    private void buildStartOverlay() {
        Label title = new Label("ENDURANCE STRATEGY");
        title.getStyleClass().add("start-title");
        Label subtitle = new Label("耐力赛策略 · 你不是车手，是车队策略师");
        subtitle.getStyleClass().add("start-subtitle");
        Label hint = new Label("第一次玩？建议先看 6 页新手指导（约 30 秒）");
        hint.getStyleClass().add("start-hint");

        Button guide = new Button("新手指导");
        guide.getStyleClass().add("primary-button");
        guide.setPrefWidth(200);
        guide.setOnAction(e -> openGuide());

        Button start = new Button("直接开始比赛");
        start.getStyleClass().add("primary-button");
        start.setPrefWidth(200);
        start.setOnAction(e -> dismissStartOverlay());

        Button calendar = new Button("选择分站");
        calendar.getStyleClass().add("ghost-button");
        calendar.setPrefWidth(200);
        calendar.setOnAction(e -> openCalendar());

        HBox row = new HBox(12, start, calendar);
        row.setAlignment(Pos.CENTER);
        startOverlay.getChildren().addAll(title, subtitle, hint, guide, row);
        startOverlay.setAlignment(Pos.CENTER);
        startOverlay.getStyleClass().add("start-overlay");
        startOverlay.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(startOverlay, Pos.CENTER);
        startOverlay.setVisible(false);
        startOverlay.setManaged(false);
    }

    /** 新手指导：6 页，最后一页直接开赛。 */
    private void buildGuideOverlay() {
        guideTitle.getStyleClass().add("guide-title");
        guideBody.getStyleClass().add("guide-text");
        guideBody.setWrapText(true);
        guideBody.setPrefWidth(520);
        guideStep.getStyleClass().add("guide-step");

        guidePrev.getStyleClass().add("ghost-button");
        guidePrev.setOnAction(e -> {
            if (guidePage > 0) {
                guidePage--;
                showGuidePage();
            }
        });

        guideNext.getStyleClass().add("primary-button");
        guideNext.setOnAction(e -> {
            if (guidePage < GUIDE_PAGES.size() - 1) {
                guidePage++;
                showGuidePage();
            } else {
                dismissStartOverlay();
            }
        });

        Button skip = new Button("跳过指导");
        skip.getStyleClass().add("ghost-button");
        skip.setOnAction(e -> dismissStartOverlay());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(10, guidePrev, spacer, skip, guideNext);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.setPrefWidth(520);

        guideOverlay.getChildren().addAll(guideTitle, guideBody, guideStep, actions);
        guideOverlay.setAlignment(Pos.CENTER);
        guideOverlay.getStyleClass().add("guide-overlay");
        guideOverlay.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(guideOverlay, Pos.CENTER);
        guideOverlay.setVisible(false);
        guideOverlay.setManaged(false);
    }

    /** 打开第 {@code guidePage} 页指导内容。 */
    private void showGuidePage() {
        GuidePage page = GUIDE_PAGES.get(guidePage);
        guideTitle.setText(page.title());
        guideBody.setText(page.body());
        guideStep.setText("新手指导 · 第 " + (guidePage + 1) + " / " + GUIDE_PAGES.size() + " 页");
        guidePrev.setDisable(guidePage == 0);
        guideNext.setText(guidePage == GUIDE_PAGES.size() - 1 ? "开始比赛" : "下一步");
    }

    /** 启动时显示开始界面，并暂停比赛等待玩家决定。 */
    private void showStartOverlay() {
        startOverlay.setVisible(true);
        startOverlay.setManaged(true);
        guideOverlay.setVisible(false);
        guideOverlay.setManaged(false);
        if (session != null) {
            session.pause();
        }
    }

    /** 从开始界面 / 指导进入比赛。 */
    public void dismissStartOverlay() {
        startOverlay.setVisible(false);
        startOverlay.setManaged(false);
        guideOverlay.setVisible(false);
        guideOverlay.setManaged(false);
        guidePage = 0;
        if (session != null && !session.isFinished()) {
            session.resume();
        }
        refresh();
    }

    /** 从开始界面打开新手指导。 */
    public void openGuide() {
        startOverlay.setVisible(false);
        startOverlay.setManaged(false);
        guideOverlay.setVisible(true);
        guideOverlay.setManaged(true);
        guidePage = 0;
        showGuidePage();
    }

    /** 开始界面是否可见（自检用）。 */
    public boolean isStartOverlayVisible() {
        return startOverlay.isVisible();
    }

    /** 新手指导是否可见（自检用）。 */
    public boolean isGuideOverlayVisible() {
        return guideOverlay.isVisible();
    }

    /** 当前指导页（0 为第一页）。 */
    public int guidePage() {
        return guidePage;
    }

    /** 指导总页数。 */
    public int guidePageCount() {
        return GUIDE_PAGES.size();
    }

    /** 翻到下一/上一页（自检用）。 */
    public void guideNextPage() {
        if (guidePage < GUIDE_PAGES.size() - 1) {
            guidePage++;
            showGuidePage();
        }
    }

    public void guidePrevPage() {
        if (guidePage > 0) {
            guidePage--;
            showGuidePage();
        }
    }

    /** 暖胎圈：进游戏先给玩家看清楚局面，再按开始。 */
    private void buildFormationOverlay() {
        Label title = new Label("暖胎圈");
        title.getStyleClass().add("formation-title");
        formationHint.getStyleClass().add("formation-hint");
        formationBar.setPrefWidth(320);
        formationBar.getStyleClass().add("formation-bar");

        Button skip = new Button("跳过暖胎圈");
        skip.getStyleClass().add("primary-button");
        skip.setOnAction(e -> {
            session.skipFormation();
            showToast("绿旗 · 比赛开始", "toast-weather");
            refresh();
        });

        formationOverlay.getChildren().addAll(title, formationHint, formationBar, skip);
        formationOverlay.setAlignment(Pos.CENTER);
        formationOverlay.getStyleClass().add("formation-overlay");
        formationOverlay.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(formationOverlay, Pos.CENTER);
    }

    private void updateFormationOverlay() {
        boolean warming = session.isFormationLap();
        formationOverlay.setVisible(warming);
        formationOverlay.setManaged(warming);
        if (warming) {
            formationBar.setProgress(session.formationProgress());
            formationHint.setText(String.format(java.util.Locale.ROOT,
                    "赛车正在编队 · 还有 %.0f%% 出发", (1 - session.formationProgress()) * 100));
        }
    }

    private void buildFlagBadge() {
        flagBar.setPrefSize(7, 38);
        flagBar.setMinSize(7, 38);
        flagBar.setStyle("-fx-background-color: #22C55E;");
        flagName.getStyleClass().add("flag-name");
        flagMeaning.getStyleClass().add("flag-meaning");
        VBox text = new VBox(1, flagName, flagMeaning);
        flagBadge.getChildren().addAll(flagBar, text);
        flagBadge.setAlignment(Pos.CENTER_LEFT);
        flagBadge.getStyleClass().add("flag-badge");
        flagBadge.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        flagBadge.setMaxWidth(Region.USE_PREF_SIZE);
    }

    private void buildMajorBanner() {
        Label title = new Label("赛会通告");
        title.getStyleClass().add("major-title");
        majorText.getStyleClass().add("major-text");
        majorText.setWrapText(true);

        Button go = new Button("继续比赛");
        go.getStyleClass().add("primary-button");
        go.setOnAction(e -> dismissMajor());

        Button pit = new Button("去下指令");
        pit.getStyleClass().add("ghost-button");
        pit.setOnAction(e -> {
            dismissMajor();
            statusLabel.setText("已暂停 · 在下方指令条决定这一圈要不要进站");
            session.pause();
            refresh();
        });

        HBox actions = new HBox(10, go, pit);
        majorBanner.getChildren().addAll(title, majorText, actions);
        majorBanner.getStyleClass().add("major-banner");
        majorBanner.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        majorBanner.setVisible(false);
        majorBanner.setManaged(false);
        StackPane.setAlignment(majorBanner, Pos.TOP_CENTER);
        StackPane.setMargin(majorBanner, new Insets(96, 0, 0, 0));
    }

    /** 出大事了：自动把速度降到 0.25x，等玩家看完再决定。 */
    private void raiseMajor(String message) {
        if (majorActive) {
            majorText.setText(message);
            return;
        }
        majorActive = true;
        speedBeforeMajor = session.getSpeed();
        session.setSpeed(0.25);
        majorText.setText(message);
        majorBanner.setVisible(true);
        majorBanner.setManaged(true);
    }

    private void dismissMajor() {
        if (!majorActive) {
            return;
        }
        majorActive = false;
        session.setSpeed(speedBeforeMajor);
        majorBanner.setVisible(false);
        majorBanner.setManaged(false);
    }

    private Node buildHeader() {
        Label brand = new Label("ENDURANCE STRATEGY");
        brand.getStyleClass().add("brand");

        Label brandSub = new Label("耐力赛策略");
        brandSub.getStyleClass().add("brand-sub");

        Region divider = new Region();
        divider.getStyleClass().add("divider");
        divider.setPrefWidth(1);

        trackLabel.getStyleClass().add("header-strong");
        lapLabel.getStyleClass().add("header-strong");
        weatherLabel.getStyleClass().add("weather-chip");

        safetyCarLabel.getStyleClass().add("safety-chip");
        safetyCarLabel.setVisible(false);
        safetyCarLabel.setManaged(false);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        buildRoundStrip();

        HBox header = new HBox(12,
                new VBox(0, brand, brandSub),
                divider, trackLabel, lapLabel,
                spacer, roundStrip, safetyCarLabel, weatherLabel);
        header.getStyleClass().add("header");
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(12, 18, 12, 18));
        return header;
    }

    private Node buildSidebar() {
        standingsPanel.getStyleClass().add("side-panel");
        carStatusPanel.getStyleClass().add("side-panel");

        // 排名表放滚动容器里：车队多的时候不会把车况面板挤出屏幕
        ScrollPane standingsScroll = new ScrollPane(standingsPanel);
        standingsScroll.setFitToWidth(true);
        standingsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        standingsScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        standingsScroll.getStyleClass().add("sidebar-scroll");
        VBox.setVgrow(standingsScroll, Priority.ALWAYS);
        carStatusPanel.setMinHeight(Region.USE_PREF_SIZE);
        VBox sidebar = new VBox(10, weatherPanel, standingsScroll, carStatusPanel);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPadding(new Insets(12));
        sidebar.setPrefWidth(432);
        sidebar.setMinWidth(392);
        sidebar.setMaxWidth(480);
        VBox.setVgrow(standingsPanel, Priority.ALWAYS);
        return sidebar;
    }

    private static String speedLabel(double speed) {
        if (Math.abs(speed - 0.5) < 1e-6) {
            return "0.5x";
        }
        if (Math.abs(speed - 1.25) < 1e-6) {
            return "1.25x";
        }
        return "1x";
    }

    private Node buildBottom() {
        Button stepButton = new Button("下一圈");
        stepButton.getStyleClass().add("ghost-button");
        stepButton.setOnAction(e -> session.stepOnce());
        stepButton.setTooltip(new Tooltip("N：暂停并推进一圈"));

        playButton.getStyleClass().add("primary-button");
        playButton.setOnAction(e -> togglePlay());
        playButton.setTooltip(new Tooltip("空格：暂停 / 继续"));

        ToggleGroup speedGroup = new ToggleGroup();
        HBox speedBox = new HBox(4);
        // 只有 0.5 / 1 / 1.25 三档：再快就看不清车在干什么了
        for (double speed : new double[]{0.5, 1, 1.25}) {
            ToggleButton button = new ToggleButton(speedLabel(speed));
            button.getStyleClass().add("speed-button");
            button.setToggleGroup(speedGroup);
            button.setUserData(speed);
            button.setFocusTraversable(false);
            if (speed == 1) {
                button.setSelected(true);
            }
            speedBox.getChildren().add(button);
        }
        speedGroup.selectedToggleProperty().addListener((obs, oldValue, newValue) -> {
            if (newValue != null && session != null) {
                session.setSpeed((double) newValue.getUserData());
            }
        });

        raceProgress.setMaxWidth(Double.MAX_VALUE);
        raceProgress.getStyleClass().add("race-progress");
        HBox.setHgrow(raceProgress, Priority.ALWAYS);

        statusLabel.getStyleClass().add("status");
        statusLabel.setMinWidth(240);

        Button saveButton = new Button("存档");
        saveButton.getStyleClass().add("ghost-button");
        saveButton.setOnAction(e -> saveRace());
        saveButton.setTooltip(new Tooltip("Ctrl+S：保存当前比赛"));

        Button loadButton = new Button("读档");
        loadButton.getStyleClass().add("ghost-button");
        loadButton.setOnAction(e -> loadRace());

        Button calendarButton = new Button("赛历");
        calendarButton.getStyleClass().add("ghost-button");
        calendarButton.setOnAction(e -> openCalendar());

        Button teamButton = new Button("我的车队");
        teamButton.getStyleClass().add("ghost-button");
        teamButton.setOnAction(e -> openTeamSettings());

        Button historyButton = new Button("战绩");
        historyButton.getStyleClass().add("ghost-button");
        historyButton.setOnAction(e -> HistoryWindow.show(getRoot().getScene().getWindow()));

        HBox controls = new HBox(12, playButton, stepButton, speedBox, calendarButton, teamButton, saveButton,
                loadButton, historyButton, raceProgress, statusLabel);
        controls.getStyleClass().add("controls");
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.setPadding(new Insets(10, 18, 10, 18));

        VBox bottom = new VBox(controls, playerPanel);
        bottom.getStyleClass().add("bottom-area");
        return bottom;
    }

    // ------------------------------------------------------------------
    // 比赛生命周期
    // ------------------------------------------------------------------

    /** 开始一场新比赛。 */
    public void startRace(Track track, long seed) {
        RaceSetup.RaceLineup next = RaceSetup.build(data, track, track.defaultLaps(), seed);
        installRace(track, next, new RaceSimulator(next.config(), next.strategies()));
        session.start();
        refresh();
    }

    private void installRace(Track track, RaceSetup.RaceLineup next, RaceSimulator nextSimulator) {
        this.track = track;
        playerPanel.applyTrackRestrictions(track);
        if (session != null) {
            session.stop();
        }
        // 旧比赛的 AI 线程池必须关掉，否则每切一次赛道就漏一个池子
        if (lineup != null) {
            lineup.close();
        }
        this.lineup = next;
        this.simulator = nextSimulator;
        this.session = new RaceSession(simulator);
        this.selectedCarNumber = null;
        this.toastedEvents = 0;
        this.resultShown = false;

        toastLayer.getChildren().clear();
        hideResultOverlay();
        playerPanel.bind(lineup.playerCar(), lineup.playerStrategy());
        if (lineup.playerCar() != null) {
            selectedCarNumber = lineup.playerCar().number();
        }

        session.setOnUpdate(this::refresh);
    }

    /** 文本框、滑块及下拉框保留自己的键盘操作，覆盖层打开时不推进比赛。 */
    private void handleShortcut(KeyEvent event) {
        if (event.isConsumed() || event.isAltDown() || event.isMetaDown()
                || startOverlay.isVisible() || guideOverlay.isVisible() || resultOverlay.isVisible()) {
            return;
        }
        for (Node node = event.getTarget() instanceof Node n ? n : null;
                node != null; node = node.getParent()) {
            if (node instanceof TextInputControl || node instanceof ComboBoxBase<?>
                    || node instanceof Slider || node instanceof Spinner<?>) {
                return;
            }
        }
        if (event.isControlDown() && !event.isShiftDown() && event.getCode() == KeyCode.S) {
            saveRace();
        } else if (!event.isControlDown() && !event.isShiftDown()
                && event.getCode() == KeyCode.SPACE) {
            togglePlay();
        } else if (!event.isControlDown() && !event.isShiftDown()
                && event.getCode() == KeyCode.N) {
            session.pause();
            session.stepOnce();
            refresh();
        } else {
            return;
        }
        event.consume();
    }

    private void togglePlay() {
        if (session == null) {
            return;
        }
        if (session.isFinished()) {
            startRace(track, System.currentTimeMillis());
            return;
        }
        if (session.isRunning()) {
            session.pause();
            statusLabel.setText("已暂停 · 下指令后点「继续」");
        } else {
            session.resume();
        }
        refresh();
    }

    // ------------------------------------------------------------------
    // 刷新
    // ------------------------------------------------------------------

    /** 把仿真状态同步到界面。 */
    public void refresh() {
        if (simulator == null) {
            return;
        }
        raceMotion.update(simulator, session.phase(), session.animateStandings());
        trackView.update(simulator, session.phase(), selectedCarNumber, raceMotion);
        standingsPanel.update(simulator, selectedCarNumber, raceMotion);
        carStatusPanel.update(resolveSelectedCar());
        playerPanel.refresh();

        trackLabel.setText(track.calendarLabel());
        lapLabel.setText("第 " + simulator.completedLaps() + " / " + simulator.totalLaps() + " 圈");
        weatherLabel.setText(simulator.currentWeather().displayName());

        updateFlagBadge();
        updateFormationOverlay();
        weatherPanel.update(simulator);
        boolean safetyCar = simulator.isSafetyCarActive();
        safetyCarLabel.setVisible(safetyCar);
        safetyCarLabel.setManaged(safetyCar);

        double progress = simulator.totalLaps() == 0 ? 0
                : simulator.completedLaps() / (double) simulator.totalLaps();
        raceProgress.setProgress(progress);

        playButton.setText(simulator.isFinished() ? "再来一场"
                : session.isRunning() ? "暂停" : "继续");

        playerPanel.setRaceFinished(simulator.isFinished());
        toastNewEvents();

        if (simulator.isFinished()) {
            var winner = simulator.result().winner();
            statusLabel.setText(winner == null ? "比赛结束"
                    : "比赛结束 · 冠军 " + Format.carLabel(winner.car()));
            if (!resultShown) {
                showResultOverlay();
            }
        } else if (simulator.isSafetyCarActive()) {
            statusLabel.setText("安全车 · 还有 " + simulator.safetyCarRemaining()
                    + " 圈，现在进站更划算");
        } else {
            var latest = simulator.latestEvent();
            statusLabel.setText(latest == null ? "比赛进行中" : latest.message());
        }

        warnIfFuelLow();
    }

    /** 玩家油量见底时给个显眼提醒，避免莫名其妙的退赛。 */
/** 把当前旗语同步到左上角指示牌。 */
    private void updateFlagBadge() {
        if (simulator == null) {
            return;
        }
        com.endurance.model.RaceFlag flag = simulator.currentFlag();
        flagBar.setStyle("-fx-background-color: " + flag.colorHex() + ";");
        flagName.setText(flag.displayName());
        flagName.setStyle("-fx-text-fill: " + flag.colorHex() + ";");
        String extra = flag == com.endurance.model.RaceFlag.RED && simulator.redFlagLaps() > 0
                ? " · 还剩 " + simulator.redFlagLaps() + " 圈"
                : simulator.isSafetyCarActive() ? " · 还剩 " + simulator.safetyCarRemaining() + " 圈" : "";
        flagMeaning.setText(flag.meaning() + extra);
    }

    private void warnIfFuelLow() {
        Car player = lineup.playerCar();
        if (player == null || player.isRetired() || simulator.isFinished()) {
            return;
        }
        if (player.fuelKg() > 15 || lineup.playerStrategy().hasPending()) {
            return;
        }
        statusLabel.setText("油量只剩 " + Math.round(player.fuelKg()) + " kg，再不进站就要退赛了！");
    }

    /** 当前选中的车号，测试用。 */
    public Integer selectedCar() {
        return selectedCarNumber;
    }

    /** 指令面板，测试用。 */
    public PlayerPanel playerPanel() {
        return playerPanel;
    }

    /** 排名面板，测试用。 */
    public StandingsPanel standingsPanel() {
        return standingsPanel;
    }

    /** 车况面板当前显示的车号，测试用。 */
    public String carStatusTitle() {
        return carStatusPanel.getTitleText();
    }

    private Car resolveSelectedCar() {
        if (simulator == null) {
            return null;
        }
        for (Car car : simulator.cars()) {
            if (selectedCarNumber != null && car.number() == selectedCarNumber) {
                return car;
            }
        }
        var standings = simulator.liveStandings();
        return standings.isEmpty() ? null : standings.get(0);
    }

    // ------------------------------------------------------------------
    // 事件横幅
    // ------------------------------------------------------------------

    private void toastNewEvents() {
        var events = simulator.events();
        int currentLap = simulator.completedLaps();
        // 一帧可能跨好几圈（倍速/长帧），补上最近 20 条，别把事件丢了
        int start = Math.max(toastedEvents, events.size() - 20);
        for (int i = start; i < events.size(); i++) {
            var event = events.get(i);
            boolean isCurrentLap = event.lap() == currentLap;
            // 所有事件都进左上角播报条，重大事件另外弹横幅
            String tone = switch (event.type()) {
                case SAFETY_CAR, CRASH -> "safety";
                case PENALTY -> "penalty";
                case WEATHER_CHANGE -> "weather";
                case PIT_STOP -> "pit";
                default -> "normal";
            };
            eventFeed.push(event.lap(), event.message(), tone);
            if (!isCurrentLap) {
                // 补记的历史事件只进播报条，不再弹横幅打扰玩家
                continue;
            }

            if (event.type() == com.endurance.sim.RaceEvent.Type.WEATHER_CHANGE) {
                showToast("天气变化 · " + event.message(), "toast-weather");
                raiseMajor("天气突变：" + event.message() + "。要不要换胎？");
            } else if (event.type() == com.endurance.sim.RaceEvent.Type.SAFETY_CAR) {
                showToast("安全车 · " + event.message(), "toast-safety");
                raiseMajor("安全车出动：" + event.message() + "。现在进站最划算，要不要下去下指令？");
            } else if (event.type() == com.endurance.sim.RaceEvent.Type.CRASH) {
                showToast("事故 · " + event.message(), "toast-safety");
                raiseMajor("赛道事故：" + event.message());
            } else if (event.type() == com.endurance.sim.RaceEvent.Type.FLAG
                    && simulator.currentFlag() == com.endurance.model.RaceFlag.RED) {
                showToast("红旗 · " + event.message(), "toast-safety");
                raiseMajor("红旗：" + event.message() + "，比赛暂停，正好可以调整策略。");
            }
        }
        toastedEvents = events.size();
    }

    /** 在赛道上方弹出一条会淡出的横幅。 */
    public void showToast(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("toast", styleClass);
        toastLayer.getChildren().add(label);
        while (toastLayer.getChildren().size() > 3) {
            toastLayer.getChildren().remove(0);
        }
        FadeTransition fade = new FadeTransition(Duration.seconds(0.9), label);
        fade.setDelay(Duration.seconds(2.6));
        fade.setFromValue(1);
        fade.setToValue(0);
        fade.setOnFinished(e -> toastLayer.getChildren().remove(label));
        fade.play();
    }

    // ------------------------------------------------------------------
    // 赛后结算
    // ------------------------------------------------------------------

    private void showResultOverlay() {
        resultShown = true;
        resultOverlay.getChildren().clear();

        Label title = new Label("比赛结束");
        title.getStyleClass().add("result-title");

        var standings = simulator.result().standings();
        VBox rows = new VBox(4);
        for (int i = 0; i < Math.min(6, standings.size()); i++) {
            var entry = standings.get(i);
            Label row = new Label(String.format("%d.  #%d %s   %s",
                    entry.position(),
                    entry.car().number(),
                    entry.car().driverName(),
                    entry.retired() ? "退赛" : Format.total(entry.totalTime())));
            row.getStyleClass().add(entry.retired() ? "result-row-retired" : "result-row");
            if (lineup.playerCar() != null && entry.car().number() == lineup.playerCar().number()) {
                row.getStyleClass().add("result-row-player");
            }
            rows.getChildren().add(row);
        }

        String verdict = "比赛结束";
        if (lineup.playerCar() != null) {
            for (var entry : standings) {
                if (entry.car().number() == lineup.playerCar().number()) {
                    verdict = entry.retired()
                            ? "你的车退赛了"
                            : "你的名次：第 " + entry.position() + " 名";
                    break;
                }
            }
        }
        Label summary = new Label(verdict);
        summary.getStyleClass().add("result-summary");

        Button again = new Button("再来一场");
        again.getStyleClass().add("primary-button");
        again.setOnAction(e -> startRace(track, System.currentTimeMillis()));

        Button review = new Button("查看复盘");
        review.getStyleClass().add("ghost-button");
        review.setOnAction(e -> openReview());

        Button logButton = new Button("数据表");
        logButton.getStyleClass().add("ghost-button");
        logButton.setOnAction(e -> openRaceLog());

        HBox actions = new HBox(10, again, review, logButton);
        actions.setAlignment(Pos.CENTER_LEFT);

        resultOverlay.getChildren().addAll(title, summary, rows, actions);
        resultOverlay.setVisible(true);
        resultOverlay.setManaged(true);
    }

    /** 顶部赛历条：8 个轮次按钮，当前站高亮。 */
    private void buildRoundStrip() {
        roundStrip.setAlignment(Pos.CENTER_RIGHT);
        roundStrip.getStyleClass().add("round-strip");
        for (Track item : data.tracks()) {
            Button button = new Button(item.round() > 0 ? "R" + item.round() : "—");
            button.getStyleClass().add("round-button");
            button.setFocusTraversable(false);
            button.setTooltip(new javafx.scene.control.Tooltip(
                    item.event() + "\n" + item.name() + "\n"
                            + item.defaultLaps() + " 圈 · " + item.categories()));
            button.setUserData(item);
            button.setOnAction(e -> switchTrack(item));
            button.setDisable(item.round() == track.round());
            roundStrip.getChildren().add(button);
        }
    }

    /** 供自检脚本切站：按轮次选择。 */
    public void selectRound(int round) {
        for (Track item : data.tracks()) {
            if (item.round() == round) {
                switchTrack(item);
                return;
            }
        }
    }

    /** 当前站轮次。 */
    public int currentRound() {
        return track.round();
    }

    /** 换站：按新赛道的参数与形状重开一场。 */
    private void switchTrack(Track target) {
        if (target == null || target.round() == track.round()) {
            return;
        }
        for (Node node : roundStrip.getChildren()) {
            node.setDisable(node.getUserData() == target);
        }
        startRace(target, System.currentTimeMillis());
        statusLabel.setText("已切换到 " + target.calendarLabel());
        // 从开始界面 / 赛历选的站：选完就开赛，别让开始界面继续挡着
        if (startOverlay.isVisible() || guideOverlay.isVisible()) {
            dismissStartOverlay();
        }
    }

    /** 打开完整赛历窗口。 */
    private void openCalendar() {
        CalendarWindow.show(getRoot().getScene() == null ? null
                        : getRoot().getScene().getWindow(),
                data.tracks(), track.round(),
                this::switchTrack);
    }
    /** 打开"我的车队"设置：改车队名与车手名，保存后重开一场。 */
    private void openTeamSettings() {
        TeamSettingsWindow.show(getRoot().getScene() == null ? null
                        : getRoot().getScene().getWindow(),
                com.endurance.data.PlayerProfile.load(),
                profile -> {
                    this.data = profile.applyTo(rawData);
                    startRace(track, System.currentTimeMillis());
                    statusLabel.setText("车队已更新：" + profile);
                });
    }

    /** 打开数据表：每一圈每台车的完整账本。 */
    private void openRaceLog() {
        if (simulator == null || simulator.result() == null) {
            return;
        }
        int carNumber = lineup.playerCar() != null ? lineup.playerCar().number() : -1;
        RaceLogWindow.show(simulator.result(), carNumber,
                getRoot().getScene() == null ? null : getRoot().getScene().getWindow());
    }

    /** 打开复盘窗口：圈速曲线 + 胎况变化 + 决策评分。 */
    private void openReview() {
        if (simulator == null || simulator.result() == null) {
            return;
        }
        int carNumber = lineup.playerCar() != null ? lineup.playerCar().number()
                : simulator.result().standings().get(0).car().number();
        ReviewWindow.show(data, simulator.result(), carNumber, lineup.config(),
                getRoot().getScene() == null ? null : getRoot().getScene().getWindow());
    }

    // ------------------------------------------------------------------
    // 存档 / 读档 / 战绩
    // ------------------------------------------------------------------

    private void saveRace() {
        if (simulator == null) {
            return;
        }
        // 跑完的比赛存下去没有意义，读回来只会「复活」一场已结束的比赛
        if (simulator.isFinished()) {
            statusLabel.setText("比赛已结束，不需要存档");
            return;
        }
        try {
            // 存档要把「是否还在暖胎圈」一起记下，读档后据此恢复比赛阶段
            RaceSave.save(simulator, session.isFormationLap(), RaceSave.defaultFile());
            statusLabel.setText("已存档 · 第 " + simulator.completedLaps() + " / "
                    + simulator.totalLaps() + " 圈（saves/race.json）");
        } catch (Exception e) {
            showError("存档失败", e.getMessage());
        }
    }

    private void loadRace() {
        Path file = RaceSave.defaultFile();
        if (!Files.isRegularFile(file)) {
            statusLabel.setText("没有找到存档（saves/race.json）");
            return;
        }
        try {
            loadRace(file);
        } catch (Exception e) {
            showError("读档失败", e.getMessage());
        }
    }

    /** 完整恢复到临时比赛，全部成功后才替换现场；坏档不会破坏当前进度。 */
    public void loadRace(Path file) throws java.io.IOException {
        RaceSave.Meta meta = RaceSave.peek(file.toFile());
        Track savedTrack = data.track(meta.trackId());
        RaceSetup.RaceLineup next = RaceSetup.build(data, savedTrack, meta.totalLaps(), meta.seed());
        RaceSimulator restored;
        try {
            restored = new RaceSimulator(next.config(), next.strategies());
            Map<String, TireCompound> tires = new LinkedHashMap<>();
            for (TireCompound tire : data.tires()) {
                tires.put(tire.id(), tire);
            }
            RaceSave.restore(file.toFile(), restored, tires);
        } catch (java.io.IOException | RuntimeException e) {
            next.close();
            throw e;
        }
        installRace(savedTrack, next, restored);
        session.restorePhase(meta.formationLap());
        startOverlay.setVisible(false);
        startOverlay.setManaged(false);
        guideOverlay.setVisible(false);
        guideOverlay.setManaged(false);
        toastedEvents = simulator.events().size();
        refresh();
        statusLabel.setText("已读档 · 从第 " + simulator.completedLaps() + " 圈继续（已暂停）");
    }

    /** 比赛结束时把成绩写进历史战绩。 */
    private void recordHistory() {
        if (simulator == null || simulator.result() == null) {
            return;
        }
        try {
            Car player = lineup.playerCar();
            int position = 0;
            boolean retired = false;
            double playerTime = 0;
            double bestLap = 0;
            for (var entry : simulator.result().standings()) {
                if (player != null && entry.car().number() == player.number()) {
                    position = entry.position();
                    retired = entry.retired();
                    playerTime = entry.totalTime();
                    bestLap = entry.car().bestLapTime() == Double.MAX_VALUE
                            ? 0 : entry.car().bestLapTime();
                }
            }
            int score = player == null ? 0
                    : RaceReport.analyze(simulator.result(), player.number(), data,
                    lineup.config()).score();
            var winner = simulator.result().winner();
            RaceHistory.append(RaceHistory.record(
                    track.name(), simulator.totalLaps(), position, retired, playerTime,
                    player == null ? 0 : player.pitStops(), bestLap, score,
                    winner == null ? "—" : winner.car().driverName()));
        } catch (Exception e) {
            System.err.println("写入历史战绩失败: " + e.getMessage());
        }
    }

    private void showError(String title, String message) {
        javafx.scene.control.Alert alert =
                new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void hideResultOverlay() {
        resultOverlay.setVisible(false);
        resultOverlay.setManaged(false);
    }

    // ------------------------------------------------------------------

    public BorderPane getRoot() {
        return root;
    }

    public RaceSimulator getSimulator() {
        return simulator;
    }

    public RaceSession getSession() {
        return session;
    }

    public PlayerPanel getPlayerPanel() {
        return playerPanel;
    }

    public RaceSetup.RaceLineup getLineup() {
        return lineup;
    }

    public Track getTrack() {
        return track;
    }

    public boolean isResultShown() {
        return resultShown;
    }

    /** 供自检脚本强制刷新一帧。 */
    public void refreshNow() {
        refresh();
    }

    /** 供自检脚本选中某辆车。 */
    public void selectCar(int number) {
        this.selectedCarNumber = number;
        refresh();
    }
}
