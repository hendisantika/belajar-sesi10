-- V3_10122026_0502__create_user_profile_and_seed_roles.sql : Sesi 10 (JWT + RBAC)
-- user_profile: user -> perusahaan. Nilai company_id masuk ke claim JWT "company_id" dan dipakai
-- journal/report-service untuk memfilter data per perusahaan (anti-BOLA, OWASP API1).

CREATE TABLE user_profile (
    username   VARCHAR(50) PRIMARY KEY REFERENCES users (username),
    full_name  VARCHAR(100) NOT NULL,
    company_id VARCHAR(30)  NOT NULL
);

-- User lab tambahan (password: secret, hash BCrypt). HANYA UNTUK LAB.
--   rina  : APPROVER  -> menyetujui jurnal (bukan pembuatnya)
--   admin : ADMIN     -> master data COA & kunci periode
--   andi  : ACCOUNTANT di perusahaan lain (AUTOCHEM-02) -> demo BOLA
INSERT INTO users (username, password, enabled) VALUES
    ('rina',  '{bcrypt}$2a$10$tlt1g4fO/Ldk553aDttAY.RyAKbUkz3cDRf1JYmJWWhBvHv537u.C', true),
    ('admin', '{bcrypt}$2a$10$ePzT1cQDL.6v52B55val4uC.NCtxjN0dR6YlqZacuV2f6QYhGpqhS', true),
    ('andi',  '{bcrypt}$2a$10$At3qC.4ndsKjbK4pkhWRpOWHP9cdkju5eGPd8cneeHck0hzdeaYme', true);

INSERT INTO authorities (username, authority) VALUES
    ('rina',  'ROLE_APPROVER'),
    ('admin', 'ROLE_ADMIN'),
    ('andi',  'ROLE_ACCOUNTANT');

INSERT INTO user_profile (username, full_name, company_id) VALUES
    ('budi',  'Budi Santoso',   'AUTOCHEM-01'),
    ('rina',  'Rina Wijaya',    'AUTOCHEM-01'),
    ('sari',  'Sari Lestari',   'AUTOCHEM-01'),
    ('admin', 'Admin Autochem', 'AUTOCHEM-01'),
    ('andi',  'Andi Pratama',   'AUTOCHEM-02');
