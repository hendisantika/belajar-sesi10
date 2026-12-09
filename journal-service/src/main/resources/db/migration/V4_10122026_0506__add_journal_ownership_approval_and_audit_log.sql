-- V4_10122026_0506__add_journal_ownership_approval_and_audit_log.sql : Sesi 10 (RBAC, SoD, anti-BOLA)
--   company_id  : pemilik data (claim JWT company_id). Semua query jurnal/ledger difilter dengan kolom ini.
--   created_by  : pembuat jurnal (claim sub), approved_by: penyetuju. Pembuat != penyetuju (segregation of duties).
--   status      : DRAFT -> APPROVED -> POSTED

ALTER TABLE journal_entry
    ADD COLUMN company_id  VARCHAR(30),
    ADD COLUMN created_by  VARCHAR(50),
    ADD COLUMN approved_by VARCHAR(50),
    ADD COLUMN approved_at TIMESTAMPTZ;

-- Jurnal lab yang sudah POSTED: milik AUTOCHEM-01, dibuat budi dan disetujui rina
UPDATE journal_entry
SET company_id = 'AUTOCHEM-01', created_by = 'budi', approved_by = 'rina', approved_at = posted_at;

ALTER TABLE journal_entry
    ALTER COLUMN company_id SET NOT NULL,
    ALTER COLUMN created_by SET NOT NULL;

ALTER TABLE journal_entry DROP CONSTRAINT journal_entry_status_check;
ALTER TABLE journal_entry
    ADD CONSTRAINT journal_entry_status_check CHECK (status IN ('DRAFT', 'APPROVED', 'POSTED')),
    -- lapisan pertahanan kedua: aturan SoD juga dijaga database
    ADD CONSTRAINT chk_journal_approver_not_creator CHECK (approved_by IS NULL OR approved_by <> created_by),
    ADD CONSTRAINT chk_journal_posted_was_approved CHECK (status <> 'POSTED' OR approved_by IS NOT NULL);

CREATE INDEX idx_journal_entry_company_date ON journal_entry (company_id, entry_date);

-- Audit trail aksi sensitif (OWASP A09). Dibaca AUDITOR lewat GET /api/v1/audit-logs.
CREATE TABLE audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    action      VARCHAR(40) NOT NULL,     -- JOURNAL_CREATED, JOURNAL_APPROVED, JOURNAL_POSTED, ...
    reference   VARCHAR(50) NOT NULL,     -- nomor jurnal / kode akun / kode periode
    actor       VARCHAR(50) NOT NULL,     -- claim sub
    company_id  VARCHAR(30) NOT NULL,     -- claim company_id
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_log_company_time ON audit_log (company_id, occurred_at DESC);

-- Data lab perusahaan lain (AUTOCHEM-02, dibuat andi) untuk demo BOLA:
-- user AUTOCHEM-01 yang menebak id jurnal ini harus mendapat 404, bukan datanya.
INSERT INTO journal_entry (entry_no, entry_date, description, status, company_id, created_by)
VALUES ('JV-2026-' || lpad(nextval('journal_entry_no_seq')::text, 4, '0'), DATE '2026-11-15',
        'Sewa kantor cabang AUTOCHEM-02 November 2026', 'DRAFT', 'AUTOCHEM-02', 'andi');

INSERT INTO journal_line (journal_entry_id, line_no, account_id, debit, credit, memo)
SELECT j.id, v.line_no, a.id, v.debit, v.credit, v.memo
FROM (VALUES
    (1, '6201', 7500000.00,       0.00, 'Sewa cabang'),
    (2, '1102',       0.00, 7500000.00, 'Sewa cabang')
) AS v (line_no, account_code, debit, credit, memo)
JOIN journal_entry j ON j.company_id = 'AUTOCHEM-02' AND j.description = 'Sewa kantor cabang AUTOCHEM-02 November 2026'
JOIN account a ON a.code = v.account_code;

INSERT INTO audit_log (action, reference, actor, company_id, occurred_at)
SELECT 'JOURNAL_POSTED', entry_no, 'budi', company_id, posted_at FROM journal_entry WHERE status = 'POSTED';
