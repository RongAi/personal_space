package com.personalspace.llm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 大模型模块配置（application.yml 中 {@code llm.*}）。
 */
@ConfigurationProperties(prefix = "llm")
public class LlmProperties {

    private final Crypto crypto = new Crypto();
    private final Sso sso = new Sso();
    private final Http http = new Http();
    private final Chat chat = new Chat();
    private final Log log = new Log();

    public Crypto getCrypto() {
        return crypto;
    }

    public Sso getSso() {
        return sso;
    }

    public Http getHttp() {
        return http;
    }

    public Chat getChat() {
        return chat;
    }

    public Log getLog() {
        return log;
    }

    public static class Crypto {
        /** 32 字节密钥的 Base64；为空时生成临时密钥（仅用于本地联调）。 */
        private String key = "";
        /** 密钥版本标识，写入密文前缀。 */
        private String keyId = "v1";

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }
    }

    public static class Sso {
        private final Datasource datasource = new Datasource();

        public Datasource getDatasource() {
            return datasource;
        }
    }

    public static class Datasource {
        private String url = "jdbc:mysql://127.0.0.1:3306/sso_core";
        private String username = "";
        private String password = "";

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class Http {
        private int connectTimeoutMs = 5000;
        private int firstTokenTimeoutMs = 20000;
        private int maxTotalTimeoutMs = 300000;
        private int maxRetries = 2;
        private boolean allowPrivateNetwork = false;

        public int getConnectTimeoutMs() {
            return connectTimeoutMs;
        }

        public void setConnectTimeoutMs(int connectTimeoutMs) {
            this.connectTimeoutMs = connectTimeoutMs;
        }

        public int getFirstTokenTimeoutMs() {
            return firstTokenTimeoutMs;
        }

        public void setFirstTokenTimeoutMs(int firstTokenTimeoutMs) {
            this.firstTokenTimeoutMs = firstTokenTimeoutMs;
        }

        public int getMaxTotalTimeoutMs() {
            return maxTotalTimeoutMs;
        }

        public void setMaxTotalTimeoutMs(int maxTotalTimeoutMs) {
            this.maxTotalTimeoutMs = maxTotalTimeoutMs;
        }

        public int getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(int maxRetries) {
            this.maxRetries = maxRetries;
        }

        public boolean isAllowPrivateNetwork() {
            return allowPrivateNetwork;
        }

        public void setAllowPrivateNetwork(boolean allowPrivateNetwork) {
            this.allowPrivateNetwork = allowPrivateNetwork;
        }
    }

    public static class Chat {
        private String access = "admin";
        private int maxMessages = 50;
        private int maxPromptChars = 100000;
        private int rateLimitPerMinute = 20;

        public String getAccess() {
            return access;
        }

        public void setAccess(String access) {
            this.access = access;
        }

        public int getMaxMessages() {
            return maxMessages;
        }

        public void setMaxMessages(int maxMessages) {
            this.maxMessages = maxMessages;
        }

        public int getMaxPromptChars() {
            return maxPromptChars;
        }

        public void setMaxPromptChars(int maxPromptChars) {
            this.maxPromptChars = maxPromptChars;
        }

        public int getRateLimitPerMinute() {
            return rateLimitPerMinute;
        }

        public void setRateLimitPerMinute(int rateLimitPerMinute) {
            this.rateLimitPerMinute = rateLimitPerMinute;
        }
    }

    public static class Log {
        /** 是否记录脱敏的提示词摘要（默认关闭，不保存对话原文）。 */
        private boolean promptSummary = false;

        public boolean isPromptSummary() {
            return promptSummary;
        }

        public void setPromptSummary(boolean promptSummary) {
            this.promptSummary = promptSummary;
        }
    }
}
