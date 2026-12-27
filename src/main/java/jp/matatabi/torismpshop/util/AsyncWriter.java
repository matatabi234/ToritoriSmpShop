package jp.matatabi.torismpshop.util;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** 📝 ファイル書き込みを専用の1本スレッドで順番に行う（ログ・利用回数・紐付け用） */
public final class AsyncWriter {
    private static ExecutorService ex;

    private AsyncWriter() {}

    public static synchronized void init() {
        if (ex != null && !ex.isShutdown()) return;
        ex = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "ToriSmpShop-IO");
            t.setDaemon(true);
            return t;
        });
    }

    /** 一時ファイル経由で全体を置き換える */
    public static void writeAtomic(File file, String content) {
        run(() -> {
            try {
                File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
                Files.writeString(tmp.toPath(), content, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp.toPath(), file.toPath(),
                            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
    }

    /** 末尾に1行追記する */
    public static void append(File file, String line) {
        run(() -> {
            try {
                Files.writeString(file.toPath(), line + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
    }

    /** 同じ書き込みスレッドで任意の処理を順番に実行する */
    public static void submit(Runnable r) {
        run(r);
    }

    private static synchronized void run(Runnable r) {
        if (ex == null || ex.isShutdown()) {
            r.run();   // 停止後などは、その場で書く
        } else {
            ex.execute(r);
        }
    }

    public static synchronized void shutdown() {
        if (ex == null) return;
        ex.shutdown();
        try {
            ex.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        ex = null;
    }
}
