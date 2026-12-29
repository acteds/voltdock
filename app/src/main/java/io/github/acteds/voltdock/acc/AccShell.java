package io.github.acteds.voltdock.acc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Runs bounded root commands and normalizes ACC's error output. */
final class AccShell {
    static final String PROBE =
            "if [ \"$(id -u)\" != 0 ]; then echo '需要 root 授权'; exit 80; fi\n"
            + "for acc in /dev/acc /dev/.vr25/acc/acc /system/bin/acc /system/xbin/acc "
            + "/sbin/acc /data/adb/vr25/acc/acc.sh; do [ -x \"$acc\" ] && break; done\n"
            + "if [ ! -x \"$acc\" ]; then echo '未找到 ACC 命令，请检查模块是否启用'; exit 81; fi\n";
    private static final String TIMEOUT = "ACC 响应超时。请检查 root 授权，刷新后确认当前配置。";

    static String run(String command) throws Exception {
        final Process process;
        try {
            process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("未能启动 su。请检查手机的 root 管理器及应用授权。", e);
        }
        FutureTask<String> result = new FutureTask<>(() -> {
            try (InputStream in = process.getInputStream()) {
                ByteArrayOutputStream saved = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    if (saved.size() + count > 196608) throw new IOException("ACC 输出超过读取上限。");
                    saved.write(buffer, 0, count);
                }
                String output = new String(saved.toByteArray(), StandardCharsets.UTF_8).trim();
                int code = process.waitFor();
                if (code != 0) {
                    String message = output.isEmpty() ? "请检查 root 授权和 ACC 安装。" : output;
                    if (message.length() > 260) message = message.substring(message.length() - 260);
                    throw new IOException("ACC 调用失败（" + code + "）：" + message);
                }
                return output;
            }
        });
        Thread reader = new Thread(result, "acc-command-output");
        reader.setDaemon(true);
        try {
            process.getOutputStream().close();
            reader.start();
            return result.get(45, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IOException(TIMEOUT, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception) throw (Exception) e.getCause();
            throw new IOException("ACC 输出读取失败。", e);
        } finally {
            process.destroy();
            result.cancel(true);
        }
    }

    private AccShell() {}
}
