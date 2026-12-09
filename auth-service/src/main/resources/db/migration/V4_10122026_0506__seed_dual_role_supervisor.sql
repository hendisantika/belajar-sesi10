-- V4_10122026_0506__seed_dual_role_supervisor.sql : Sesi 10 (segregation of duties)
-- dedi memegang DUA role (ACCOUNTANT + APPROVER), umum di perusahaan kecil. Role saja tidak cukup:
-- journal-service tetap menolak (403) bila dedi menyetujui jurnal yang dibuatnya sendiri.
-- HANYA UNTUK LAB (password: secret).
INSERT INTO users (username, password, enabled) VALUES
    ('dedi', '{bcrypt}$2a$10$5vkD2LXhkN.7Fc1RPdjQWeTIEfQ8ZnXQWD2gBBYk.aKuRO7kKFD5e', true);

INSERT INTO authorities (username, authority) VALUES
    ('dedi', 'ROLE_ACCOUNTANT'),
    ('dedi', 'ROLE_APPROVER');

INSERT INTO user_profile (username, full_name, company_id) VALUES
    ('dedi', 'Dedi Kurniawan', 'AUTOCHEM-01');
