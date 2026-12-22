package com.endurance.dev;

import com.endurance.data.DataLoader;
import com.endurance.data.GameData;
import com.endurance.model.Track;
import com.endurance.ui.MainWindow;
import com.endurance.ui.Theme;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.CountDownLatch;

/**
 * 开发期快照工具：渲染开始界面与新手指导（共 7 张）。
 *
 * <p>用法：{@code StartSnapshot 输出目录 [宽] [高]}，输出
 * {@code start.png}、{@code guide-1.png} ... {@code guide-6.png}。</p>
 */
public final class StartSnapshot {

    private StartSnapshot() {
    }

    public static void main(String[] args) throws Exception {
        com.endurance.util.FxEnv.configure();
        String dir = args.length > 0 ? args[0] : "screenshots";
        int width = args.length > 1 ? Integer.parseInt(args[1]) : 1360;
        int height = args.length > 2 ? Integer.parseInt(args[2]) : 820;

        CountDownLatch latch = new CountDownLatch(1);

        Platform.startup(() -> {
            try {
                GameData data = DataLoader.loadDefault();
                Track track = data.defaultTrack();
                MainWindow window = new MainWindow(data, track);

                Scene scene = new Scene(window.getRoot(), width, height);
                Theme.apply(scene);
                window.getRoot().applyCss();
                window.getRoot().resize(width, height);
                window.getRoot().layout();

                File outDir = new File(dir);
                outDir.mkdirs();

                // 开始界面
                layoutAndShot(window, width, height, new File(outDir, "start.png"));

                // 新手指导 6 页
                window.openGuide();
                for (int page = 1; page <= window.guidePageCount(); page++) {
                    layoutAndShot(window, width, height,
                            new File(outDir, "guide-" + page + ".png"));
                    if (page < window.guidePageCount()) {
                        window.guideNextPage();
                    }
                }
                System.out.println("START_SNAPSHOT_OK " + outDir.getAbsolutePath());
            } catch (Throwable t) {
                t.printStackTrace();
            } finally {
                latch.countDown();
            }
        });

        latch.await();
        Platform.exit();
        System.exit(0);
    }

    private static void layoutAndShot(MainWindow window, int width, int height, File target)
            throws Exception {
        window.getRoot().applyCss();
        window.getRoot().resize(width, height);
        window.getRoot().layout();
        WritableImage image = window.getRoot()
                .snapshot(new SnapshotParameters(), new WritableImage(width, height));
        writePng(image, target);
        System.out.println("SNAPSHOT_OK " + target.getAbsolutePath());
    }

    private static void writePng(WritableImage image, File target) throws Exception {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        BufferedImage buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                buffered.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(buffered, "png", target);
    }
}
