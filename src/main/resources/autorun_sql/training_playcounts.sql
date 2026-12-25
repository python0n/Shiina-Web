CREATE TABLE IF NOT EXISTS `training_playcounts` (
    user_id INT NOT NULL,
    month CHAR(7) NOT NULL,
    plays INT NOT NULL,
    PRIMARY KEY (user_id, month)
) ENGINE=InnoDB;
