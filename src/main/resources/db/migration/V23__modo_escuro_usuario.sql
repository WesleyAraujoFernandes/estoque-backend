-- Aparência do sistema escolhida por cada usuário. O padrão é o modo escuro.
ALTER TABLE usuario ADD COLUMN modo_escuro BOOLEAN NOT NULL DEFAULT TRUE;
