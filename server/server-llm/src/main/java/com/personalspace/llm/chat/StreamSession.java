package com.personalspace.llm.chat;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 单次 SSE 输出会话：负责心跳、上游流关闭与客户端断连标记。
 */
public class StreamSession {

    private final OutputStream output;
    private final ScheduledFuture<?> heartbeat;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicReference<InputStream> upstream = new AtomicReference<>();
    private final AtomicBoolean clientAborted = new AtomicBoolean();
    private final AtomicBoolean timedOut = new AtomicBoolean();
    private final AtomicBoolean firstToken = new AtomicBoolean();

    public StreamSession(OutputStream output, ScheduledExecutorService scheduler) {
        this.output = output;
        this.heartbeat = scheduler.scheduleAtFixedRate(this::ping, 15, 15, TimeUnit.SECONDS);
    }

    public void attachUpstream(InputStream inputStream) {
        upstream.set(inputStream);
        if (closed.get()) {
            closeQuietly(inputStream);
        }
    }

    public void sendData(String json) throws IOException {
        write("data: " + json + "\n\n");
    }

    public void sendDone() throws IOException {
        write("data: [DONE]\n\n");
    }

    public void sendError(String json) throws IOException {
        write("event: error\ndata: " + json + "\n\n");
    }

    public void markFirstToken() {
        firstToken.set(true);
    }

    public boolean isFirstTokenReceived() {
        return firstToken.get();
    }

    public void markTimedOut() {
        timedOut.set(true);
        closeUpstream();
    }

    public boolean isTimedOut() {
        return timedOut.get();
    }

    public boolean isClientAborted() {
        return clientAborted.get();
    }

    public boolean isClosed() {
        return closed.get();
    }

    public void close() {
        if (closed.compareAndSet(false, true)) {
            heartbeat.cancel(false);
            closeUpstream();
        }
    }

    private void ping() {
        try {
            write(": ping\n\n");
        } catch (IOException ex) {
            clientAborted.set(true);
            closeUpstream();
        }
    }

    private synchronized void write(String text) throws IOException {
        if (closed.get()) {
            throw new IOException("流已关闭");
        }
        try {
            output.write(text.getBytes(StandardCharsets.UTF_8));
            output.flush();
        } catch (IOException ex) {
            clientAborted.set(true);
            closeUpstream();
            throw ex;
        }
    }

    private void closeUpstream() {
        InputStream inputStream = upstream.getAndSet(null);
        if (inputStream != null) {
            closeQuietly(inputStream);
        }
    }

    private static void closeQuietly(InputStream inputStream) {
        try {
            inputStream.close();
        } catch (IOException ignored) {
            // 主动关闭上游流，异常无需处理
        }
    }
}
