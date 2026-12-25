CREATE TABLE IF NOT EXISTS `sh_app_devices` (
  `token` varchar(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `user_id` int NOT NULL,
  `seen_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`token`),
  KEY `sh_app_devices_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
