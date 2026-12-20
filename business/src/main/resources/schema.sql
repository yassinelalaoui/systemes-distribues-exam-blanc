CREATE TABLE IF NOT EXISTS TokenEntry (
  processorName VARCHAR(255) NOT NULL,
  segment INTEGER NOT NULL,
  token BLOB,
  tokenType VARCHAR(255),
  timestamp VARCHAR(255) NOT NULL,
  owner VARCHAR(255),
  PRIMARY KEY (processorName, segment)
);
