-- One database per bounded context: Identity, Wallet Core and Notifications each own a DB.
CREATE DATABASE identity_db OWNER novabank;
CREATE DATABASE wallet_db OWNER novabank;
CREATE DATABASE notification_db OWNER novabank;
