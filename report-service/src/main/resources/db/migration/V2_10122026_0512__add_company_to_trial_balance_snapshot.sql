-- V2_10122026_0512__add_company_to_trial_balance_snapshot.sql : Sesi 10 (anti-BOLA di read model)
-- Snapshot neraca saldo kini per perusahaan (claim JWT company_id): user AUTOCHEM-02 tidak boleh
-- membaca snapshot AUTOCHEM-01 saat journal-service mati.
-- Snapshot lama tidak punya company_id sehingga tidak bisa diatribusikan -> dibuang. Aman: ini salinan
-- (read model) yang dibangun ulang otomatis dari journal-service pada request berikutnya.

DELETE FROM trial_balance_snapshot_line;
DELETE FROM trial_balance_snapshot;

ALTER TABLE trial_balance_snapshot_line
    DROP CONSTRAINT trial_balance_snapshot_line_as_of_fkey,
    DROP CONSTRAINT trial_balance_snapshot_line_pkey;
ALTER TABLE trial_balance_snapshot DROP CONSTRAINT trial_balance_snapshot_pkey;

ALTER TABLE trial_balance_snapshot
    ADD COLUMN company_id VARCHAR(30) NOT NULL,
    ADD PRIMARY KEY (company_id, as_of);

ALTER TABLE trial_balance_snapshot_line
    ADD COLUMN company_id VARCHAR(30) NOT NULL,
    ADD PRIMARY KEY (company_id, as_of, account_code),
    ADD FOREIGN KEY (company_id, as_of) REFERENCES trial_balance_snapshot (company_id, as_of) ON DELETE CASCADE;
