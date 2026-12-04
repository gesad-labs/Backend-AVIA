-- US032 - Visualizacao de Notificacoes

-- 1. Novos tipos permitidos (ALERTA_SISTEMA e PROBLEMA_IDENTIFICADO).
--    O check de tipo da V3 nao aceita os novos; sem recriar, o INSERT deles falha.
--    IF EXISTS porque, em bancos que ja existiam antes do Flyway, o nome da constraint pode variar.
ALTER TABLE notificacoes DROP CONSTRAINT IF EXISTS notificacoes_tipo_check;
ALTER TABLE notificacoes
    ADD CONSTRAINT notificacoes_tipo_check CHECK (tipo IN (
        'ADICIONADO_PROJETO',
        'RESPONSAVEL_TAREFA',
        'MENCIONADO_COMENTARIO',
        'NOVO_COMENTARIO',
        'MUDANCA_STATUS',
        'IMPEDIMENTO',
        'BLOQUEIO',
        'ALERTA_SISTEMA',
        'PROBLEMA_IDENTIFICADO'
    ));

-- 2. Colunas novas. Nascem nullable: notificacoes ja existentes e notificacoes do sistema nao tem autor.
ALTER TABLE notificacoes ADD COLUMN autor_id bigint;
ALTER TABLE notificacoes ADD COLUMN mensagem character varying(500);
ALTER TABLE notificacoes
    ADD CONSTRAINT fk_notificacoes_autor FOREIGN KEY (autor_id) REFERENCES usuarios(id);

-- 3. Backfill das mencoes ja existentes.
--    Autor: comentarios.projeto_usuario_id -> projeto_usuario.usuario_id.
--    Se o autor ja saiu do projeto (projeto_usuario apagado), o autor fica null.
UPDATE notificacoes n
SET autor_id = pu.usuario_id
FROM comentarios c
         JOIN projeto_usuario pu ON pu.id = c.projeto_usuario_id
WHERE n.comentario_id = c.id
  AND n.tipo = 'MENCIONADO_COMENTARIO'
  AND n.autor_id IS NULL;

--    Tarefa: ate hoje a mencao so guardava o comentario; a tarefa vem de comentarios.tarefa_id.
UPDATE notificacoes n
SET tarefa_id = c.tarefa_id
FROM comentarios c
WHERE n.comentario_id = c.id
  AND n.tarefa_id IS NULL
  AND c.tarefa_id IN (SELECT id FROM tarefas);

-- 4. Indices para as queries do historico:
--    filtro por usuario (+ lida), join com notificacoes e ordenacao por data.
CREATE INDEX idx_npu_usuario_lida ON notificacoes_projeto_usuario (usuario_id, lida);
CREATE INDEX idx_npu_notificacao ON notificacoes_projeto_usuario (notificacao_id);
CREATE INDEX idx_notificacoes_criado_em ON notificacoes (criado_em DESC);
