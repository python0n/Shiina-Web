CREATE TABLE IF NOT EXISTS training_imports (
    user_id INT NOT NULL,
    replay CHAR(32) CHARACTER SET ascii NOT NULL,
    played_at DATETIME NOT NULL,
    data TEXT NULL,
    PRIMARY KEY (user_id, replay)
) ENGINE=InnoDB;
