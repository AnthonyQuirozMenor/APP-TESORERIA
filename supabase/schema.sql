-- Esquema PostgreSQL + RLS para Tesorería Escolar (Supabase)

CREATE TABLE IF NOT EXISTS public.parents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL,
    phone TEXT,
    default_children_count INTEGER NOT NULL DEFAULT 1 CHECK (default_children_count >= 1),
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.fund_cards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT,
    group_label TEXT,
    frequency TEXT NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY', 'MONTHLY', 'ONE_TIME')),
    total_periods INTEGER NOT NULL DEFAULT 1 CHECK (total_periods >= 1),
    start_date DATE NOT NULL DEFAULT CURRENT_DATE,
    unit_amount_cents BIGINT NOT NULL CHECK (unit_amount_cents > 0),
    multiply_by_children BOOLEAN NOT NULL DEFAULT TRUE,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.card_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    card_id UUID NOT NULL REFERENCES public.fund_cards(id) ON DELETE CASCADE,
    parent_id UUID NOT NULL REFERENCES public.parents(id) ON DELETE CASCADE,
    children_count INTEGER NOT NULL DEFAULT 1 CHECK (children_count >= 1),
    periods_count INTEGER NOT NULL CHECK (periods_count >= 1),
    period_amount_cents BIGINT NOT NULL CHECK (period_amount_cents >= 0),
    total_expected_cents BIGINT NOT NULL CHECK (total_expected_cents >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_card_members_unique_active
    ON public.card_members (card_id, parent_id)
    WHERE deleted_at IS NULL;

CREATE TABLE IF NOT EXISTS public.member_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    card_member_id UUID NOT NULL REFERENCES public.card_members(id) ON DELETE CASCADE,
    amount_cents BIGINT NOT NULL CHECK (amount_cents > 0),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    payment_method TEXT NOT NULL DEFAULT 'CASH' CHECK (payment_method IN ('CASH', 'YAPE', 'PLIN', 'TRANSFER', 'OTHER')),
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.card_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    card_id UUID NOT NULL REFERENCES public.fund_cards(id) ON DELETE CASCADE,
    type TEXT NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    concept TEXT NOT NULL,
    amount_cents BIGINT NOT NULL CHECK (amount_cents > 0),
    transaction_date DATE NOT NULL DEFAULT CURRENT_DATE,
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_parents_user_updated ON public.parents (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_fund_cards_user_updated ON public.fund_cards (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_card_members_card ON public.card_members (card_id);
CREATE INDEX IF NOT EXISTS idx_card_members_user_updated ON public.card_members (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_member_payments_member ON public.member_payments (card_member_id);
CREATE INDEX IF NOT EXISTS idx_member_payments_user_updated ON public.member_payments (user_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_card_transactions_card ON public.card_transactions (card_id);
CREATE INDEX IF NOT EXISTS idx_card_transactions_user_updated ON public.card_transactions (user_id, updated_at);

ALTER TABLE public.parents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fund_cards ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.card_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.member_payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.card_transactions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Owner full access on parents" ON public.parents;
CREATE POLICY "Owner full access on parents" ON public.parents FOR ALL
    USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Owner full access on fund_cards" ON public.fund_cards;
CREATE POLICY "Owner full access on fund_cards" ON public.fund_cards FOR ALL
    USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Owner full access on card_members" ON public.card_members;
CREATE POLICY "Owner full access on card_members" ON public.card_members FOR ALL
    USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Owner full access on member_payments" ON public.member_payments;
CREATE POLICY "Owner full access on member_payments" ON public.member_payments FOR ALL
    USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "Owner full access on card_transactions" ON public.card_transactions;
CREATE POLICY "Owner full access on card_transactions" ON public.card_transactions FOR ALL
    USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id);

-- Permisos de tabla requeridos para usuarios autenticados (filtrados por RLS)
GRANT USAGE ON SCHEMA public TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    public.parents,
    public.fund_cards,
    public.card_members,
    public.member_payments,
    public.card_transactions
TO authenticated;
