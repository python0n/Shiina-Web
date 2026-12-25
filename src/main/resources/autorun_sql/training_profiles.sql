CREATE TABLE IF NOT EXISTS training_profiles (
    user_id INT NOT NULL,
    asked_at DATETIME(3) NOT NULL,
    made_at DATETIME(3) NULL,
    data MEDIUMTEXT NULL,
    PRIMARY KEY (user_id)
) ENGINE=InnoDB;
