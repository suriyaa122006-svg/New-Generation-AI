CREATE TABLE IF NOT EXISTS users (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(80) NOT NULL,
  email VARCHAR(160) NULL,
  display_name VARCHAR(120) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_users_username (username),
  UNIQUE KEY uk_users_email (email)
);

CREATE TABLE IF NOT EXISTS model_configurations (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  provider VARCHAR(40) NOT NULL,
  model_id VARCHAR(100) NOT NULL,
  display_name VARCHAR(120) NOT NULL,
  is_default TINYINT(1) NOT NULL DEFAULT 0,
  is_enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_provider_model (provider, model_id)
);

CREATE TABLE IF NOT EXISTS assistant_preferences (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,
  default_provider VARCHAR(40) NOT NULL DEFAULT 'gemini',
  default_model VARCHAR(100) NOT NULL DEFAULT 'gemini-3.5-flash-lite',
  response_language VARCHAR(40) NOT NULL DEFAULT 'English',
  system_style VARCHAR(40) NOT NULL DEFAULT 'balanced',
  voice_enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_pref_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS chat_conversations (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  session_id VARCHAR(100) NOT NULL,
  user_id BIGINT NULL,
  title VARCHAR(200) NOT NULL DEFAULT 'New Conversation',
  provider VARCHAR(40) NOT NULL DEFAULT 'gemini',
  model VARCHAR(100) NOT NULL DEFAULT 'gemini-3.5-flash-lite',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_conv_session (session_id),
  INDEX idx_conv_updated (updated_at),
  CONSTRAINT fk_conv_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS chat_messages (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  conversation_id BIGINT NULL,
  session_id VARCHAR(100) NOT NULL,
  role VARCHAR(20) NOT NULL,
  content LONGTEXT NOT NULL,
  provider VARCHAR(40) NULL,
  model VARCHAR(100) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_chat_session_created (session_id, created_at),
  INDEX idx_chat_conv_created (conversation_id, created_at),
  CONSTRAINT fk_msg_conv FOREIGN KEY (conversation_id) REFERENCES chat_conversations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS uploaded_datasets (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  session_id VARCHAR(100) NULL,
  file_name VARCHAR(255) NOT NULL,
  row_count INT NOT NULL,
  column_count INT NOT NULL,
  columns_json LONGTEXT NOT NULL,
  summary_text LONGTEXT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_dataset_created (created_at)
);

INSERT IGNORE INTO users (id, username, email, display_name)
VALUES (1, 'local-user', 'user@localhost', 'Personal Assistant');

INSERT IGNORE INTO assistant_preferences (id, user_id, default_provider, default_model, response_language, system_style, voice_enabled)
VALUES (1, 1, 'gemini', 'gemini-3.5-flash-lite', 'English', 'balanced', 1);

INSERT IGNORE INTO model_configurations (provider, model_id, display_name, is_default, is_enabled) VALUES
('gemini', 'gemini-3.5-flash-lite', 'Gemini 3.5 Flash-Lite', 1, 1),
('gemini', 'gemini-3.5-flash', 'Gemini 3.5 Flash', 0, 1),
('gemini', 'gemini-3.8-flash', 'Gemini 3.8 Flash', 0, 1),
('gemini', 'gemini-pro-latest', 'Gemini Pro Latest', 0, 1),
('openai', 'gpt-4o-mini', 'GPT-4o Mini', 0, 1),
('openai', 'gpt-4o', 'GPT-4o', 0, 1),
('anthropic', 'claude-3-5-sonnet-latest', 'Claude 3.5 Sonnet', 0, 1),
('anthropic', 'claude-3-5-haiku-latest', 'Claude 3.5 Haiku', 0, 1);

UPDATE model_configurations
SET is_enabled = 0, is_default = 0
WHERE provider = 'gemini' AND model_id IN ('gemini-2.0-flash', 'gemini-2.0-flash-lite', 'gemini-1.5-pro', 'gemini-2.5-flash', 'gemini-2.5-flash-lite', 'gemini-2.5-pro');

UPDATE model_configurations
SET is_default = 1, is_enabled = 1
WHERE provider = 'gemini' AND model_id = 'gemini-3.5-flash-lite';

UPDATE assistant_preferences
SET default_model = 'gemini-3.5-flash-lite'
WHERE default_provider = 'gemini' AND default_model IN ('gemini-2.0-flash', 'gemini-2.0-flash-lite', 'gemini-1.5-pro', 'gemini-2.5-flash', 'gemini-2.5-flash-lite', 'gemini-3.8-flash');
