package com.lyricpatch.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 极简 HTTP GET：只取文本，带 UA / Referer / 超时，响应超过 512KB 截断。
 *
 * 取词源都是“拿一段歌词”这种小响应，不值得引入 OkHttp / 协程库；
 * 保持零依赖，SystemUI 进程里也轻。
 */
public final class Net {

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/126.0.0.0 Mobile Safari/537.36";
    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int READ_TIMEOUT_MS = 9000;
    /** 歌词再长也就几十 KB；超过这个数一定是拿到了别的东西 */
    private static final int MAX_BYTES = 512 * 1024;

    private Net() {
    }

    /** GET 返回 UTF-8 文本；失败抛异常，调用方自己当“这个源没命中”处理 */
    public static String get(String url, String referer) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "application/json,text/plain,*/*");
            if (referer != null) conn.setRequestProperty("Referer", referer);
            conn.setInstanceFollowRedirects(true);

            int code = conn.getResponseCode();
            try (InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream()) {
                if (in == null) throw new IOException("HTTP " + code);

                ByteArrayOutputStream out = new ByteArrayOutputStream(16 * 1024);
                byte[] buf = new byte[8192];
                int n;
                int total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) break;
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
