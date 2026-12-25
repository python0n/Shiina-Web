CREATE TABLE IF NOT EXISTS `sh_training_plays` (
    score_id BIGINT NOT NULL,
    user_id INT NOT NULL,
    played_at DATETIME NOT NULL,
    data TEXT NULL,
    PRIMARY KEY (score_id),
    KEY idx_user (user_id, played_at)
) ENGINE=InnoDB;
