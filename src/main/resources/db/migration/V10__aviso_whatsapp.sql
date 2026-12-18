-- Número de WhatsApp de quem recebe o aviso, só dígitos com o código do país (ex.: 5511987654321)
ALTER TABLE aviso_estoque ADD COLUMN whatsapp VARCHAR(15);
