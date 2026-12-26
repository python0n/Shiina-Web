CREATE TABLE IF NOT EXISTS `sh_two_factor` (
  `user_id` int NOT NULL,
  `secret` varchar(255) CHARACTER SET ascii NOT NULL,
  `last_step` bigint NOT NULL DEFAULT 0,
  `recovery` varchar(1000) CHARACTER SET ascii NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
