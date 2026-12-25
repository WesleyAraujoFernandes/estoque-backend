# StockOnYou · Backend

API de estoque, comandas e venda de balcão para bares e restaurantes. **Spring Boot 4.2** (Java 21), **PostgreSQL 17**,
migrações **Flyway** e login pelo **Keycloak**.

| Repositório                                                                     | O que tem                              |
|---------------------------------------------------------------------------------|----------------------------------------|
| `estoque-backend` (este)                                                        | API, backup, acesso pela rede e início com o Windows |
| [`estoque-frontend`](https://github.com/WesleyAraujoFernandes/estoque-frontend) | Telas para computador, tablet e celular |
| `estoque-infra` (privado)                                                       | Atalhos para ligar e parar os contêineres |

**Neste README:** [Como rodar](#como-rodar) · [Iniciar com o Windows](#iniciar-com-o-windows) · [Backup](#backup) ·
[Celulares e tablets](#celulares-e-tablets-da-rede) · [Autenticação](#autenticação-e-autorização) · [Modelo](#modelo) ·
[Endpoints](#endpoints) · [Estrutura](#estrutura)

## Como rodar

Pré-requisitos: JDK 21, Maven 3.9+, Docker e o Keycloak configurado ([como fazer](#configurar-o-keycloak)).

```bash
# 1. Sobe o PostgreSQL
docker compose up -d

# 2. Roda a API (o Flyway cria as tabelas e os dados iniciais)
mvn spring-boot:run
```

- API: http://localhost:8080/api
- Swagger UI: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health

Testes: `mvn test`

### Variáveis de ambiente

| Variável       | Padrão                                     |
|----------------|--------------------------------------------|
| `ESTOQUE_DB_URL` | `jdbc:postgresql://localhost:5433/estoque` |
| `ESTOQUE_DB_USER` | `estoque`                                  |
| `ESTOQUE_DB_PASSWORD` | `estoque`                                  |
| `CORS_ORIGINS` | `http://localhost:4200` (vírgula separa)   |
| `PORT`         | `8080`                                     |
| `ADMIN_EMAIL`  | `admin@estoque.local`                      |
| `KEYCLOAK_URL` | `http://localhost:8091`                    |
| `KEYCLOAK_REALM` | `estoque-realm`                          |
| `KEYCLOAK_URL_PUBLICA` | vazio; login pelos aparelhos da rede |
| `API_ENDERECO` | `127.0.0.1` (só este computador)         |
| `KEYCLOAK_CLIENT_SECRET` | lida de `keycloak.properties`    |
| `ADMIN_SENHA`  | `admin123`                                 |

## Iniciar com o Windows

`servico/instalar.ps1` compila a API, copia para `C:\StockOnYou\api` e cria a tarefa **StockOnYou - API**, que a liga sem
janela quando o usuário entra no Windows e a religa se ela cair. Execute de novo a cada atualização do backend.

```powershell
powershell -ExecutionPolicy Bypass -File servico\instalar.ps1     # instala ou atualiza
Stop-ScheduledTask -TaskName 'StockOnYou - API'                  # desliga (por exemplo, para rodar pelo Maven)
Start-ScheduledTask -TaskName 'StockOnYou - API'                 # liga
```

- O Docker Desktop precisa iniciar com o Windows. A API espera o banco ficar pronto.
- `rede.properties`, `email.properties` e `keycloak.properties` continuam nesta pasta; depois de alterá-los, desligue e ligue.
- Registros em `C:\StockOnYou\api`: `api.log` (sistema) e `servico.log` (quando ligou ou caiu).

## Backup

`backup/instalar.ps1` cria uma tarefa no Windows que copia uma vez por dia (18h) os bancos `estoque` e `keycloak_db`
para `C:\StockOnYou\backups` e guarda 30 dias. Com o computador desligado às 18h, a cópia sai quando ele for ligado.
O resultado fica em `backup.log`, e um aviso aparece na tela depois de 2 dias sem cópia.

```powershell
powershell -ExecutionPolicy Bypass -File backup\instalar.ps1               # instala ou atualiza
C:\StockOnYou\backup\backup.ps1 -Agora                                    # copia agora
C:\StockOnYou\backup\restaurar.ps1 -Testar                                # prova que as últimas cópias restauram
C:\StockOnYou\backup\restaurar.ps1 -Arquivo <cópia.dump> -Banco estoque_restaurado
```

A restauração sempre cria um banco novo. Para usá-lo, inicie a API com
`ESTOQUE_DB_URL=jdbc:postgresql://localhost:5433/estoque_restaurado`.

### Cópia no pen drive

As cópias ficam no mesmo disco dos bancos. Para tê-las também fora do computador, conecte um pen drive e execute:

```powershell
powershell -ExecutionPolicy Bypass -File backup\pendrive-instalar.ps1 -Unidade E
```

- A senha é pedida uma vez e **não há como recuperá-la**: sem ela, as cópias do pen drive não abrem. Anote-a.
- De hora em hora, com o pen drive conectado, ele recebe o que faltar, cifrado (AES-256). Depois de 7 dias sem ele, um
  aviso aparece na tela. `C:\StockOnYou\backup\pendrive.ps1` copia na hora.
- Prova de que as cópias abrem: `restaurar.ps1 -Testar -Pasta E:\StockOnYou-backups`.
- Um segundo pen drive pode ser preparado do mesmo jeito, com a mesma senha.
- São copiados só os bancos. Senhas e chaves dos arquivos `.properties` e `.env` não vão.

## Celulares e tablets da rede

A pasta `rede/` põe o sistema em HTTPS para os aparelhos do mesmo Wi-Fi. O HTTPS é obrigatório: sem ele, o navegador
não faz o login fora de `localhost`.

| Endereço                  | O que atende                                                              |
|---------------------------|---------------------------------------------------------------------------|
| `http://ENDERECO`         | Instruções e certificado, para preparar cada aparelho                     |
| `https://ENDERECO`        | A tela e a API (`/api`)                                                   |
| `https://ENDERECO:8443`   | O login. A administração do Keycloak só abre em `http://localhost:8091`   |

Só essas portas ficam abertas na rede. A API, o Keycloak e os bancos atendem apenas este computador.

```powershell
powershell -ExecutionPolicy Bypass -File rede\instalar.ps1 -Endereco 192.168.1.132   # instala ou troca o endereço
docker compose --project-directory C:\StockOnYou\rede up -d                          # liga
powershell -ExecutionPolicy Bypass -File rede\publicar-tela.ps1                      # a cada atualização do frontend
```

- **Endereço:** reserve-o no roteador para este computador. Se ele mudar, execute `instalar.ps1` de novo.
- **`rede.properties`:** gerado pelo script, fora do Git. Traz os endereços e a senha do banco, e a API o lê ao iniciar.
- **Certificado:** é próprio e fica no volume `stockonyou-rede_certificados`. Se o volume for apagado, todos os
  aparelhos precisam instalar o novo.
- **Aplicativo:** com o certificado instalado, o Chrome do aparelho instala o sistema com ícone na tela inicial. Se o
  endereço mudar, instale de novo: o ícone antigo aponta para o endereço antigo.
- **Endereço novo no Keycloak:** `node keycloak/configurar.js` inclui o de `rede.properties` no cliente `estoque-app`.

## Autenticação e autorização

O login é feito no **Keycloak**, com **OAuth2** (Authorization Code com PKCE). A API não recebe senhas:
ela só confere o token enviado em cada chamada (assinatura, validade, emissor e destinatário `estoque-api`).

```
Authorization: Bearer <token>
```

- **Keycloak:** guarda a senha, faz o login e bloqueia por alguns minutos depois de 5 senhas erradas.
- **Sistema:** guarda nome, e-mail, perfil e situação. O cadastro continua em `/api/usuarios` e é repetido
  no Keycloak; `usuario.keycloak_id` liga os dois. Uma conta do realm sem cadastro aqui não entra.
- **Verificação em duas etapas:** opcional. Cada usuário liga e desliga a sua em `/conta/verificacao`, na tela, e o login
  passa a pedir o código do aplicativo autenticador. Quem usa também precisa do código no "Esqueci minha senha". Se a
  pessoa perdeu o celular, um ADMIN remove a verificação no cadastro dela.
- **Token:** vale 5 minutos e é renovado pelo frontend. A sessão termina após 8 horas sem uso ou 12 no total.

### Configurar o Keycloak

Com o Keycloak no ar (contêiner `keycloak-estoque`, porta 8091) e o Node instalado:

```bash
node keycloak/configurar.js
```

O script cria ou corrige o realm e os clientes, e pode ser repetido. Se o administrador do Keycloak usa código no
celular, informe o do momento em `KEYCLOAK_ADMIN_CODIGO`. A chave que o backend usa para cadastrar
usuários fica em `keycloak.properties`, fora do Git; em produção, use `KEYCLOAK_CLIENT_SECRET`.
As telas de login têm o visual do StockOnYou (tema em `keycloak/temas/stockonyou`), que o script copia para o
contêiner. Na instalação de `rede/`, o tema já fica ligado ao contêiner: depois de alterá-lo, execute `rede/instalar.ps1`.
Para ligar o "Esqueci minha senha", copie `keycloak/email.exemplo.properties` para `email.properties` (fora do Git),
preencha e execute o script de novo. No Gmail, use uma senha de app. O link do e-mail vale 15 minutos.

A API lê o mesmo `email.properties` ao subir e envia por ele os avisos de estoque baixo. Quem consulta os alertas liga
os seus em `/conta/avisos`, onde também há um botão de teste. Sem o arquivo, os avisos ficam só no log.

Ao subir, a API leva para o Keycloak os usuários que ainda não estão lá. O administrador entra com `ADMIN_EMAIL` e
`ADMIN_SENHA` e cria outra senha no primeiro acesso; os demais dependem de um ADMIN definir uma senha provisória.

### Testar a API

Swagger, Bruno e Postman entram pelo Keycloak com o cliente `estoque-testes`:

- **Swagger:** botão **Authorize**, sem preencher `client_secret`.
- **Bruno (VS Code):** a primeira requisição abre o login no navegador.
- **Postman:** aba **Authorization** da coleção, **Get New Access Token**.

### Perfis de acesso

Cada usuário tem um perfil, e cada perfil tem as permissões que o administrador marcar em `/api/perfis`
(tela **Cadastros > Perfis de acesso**). Uma permissão é uma ação num módulo, como `PRODUTOS_INCLUIR`.

| Ação        | Libera                                                               |
|-------------|----------------------------------------------------------------------|
| `CONSULTAR` | Ver a tela e os dados. As outras só valem junto com ela             |
| `INCLUIR`   | Cadastrar, abrir comanda, registrar movimentação                     |
| `ALTERAR`   | Editar, lançar itens                                                 |
| `FECHAR`    | Fechar a conta, vender no balcão, cancelar comanda aberta e escolher o garçom (só em Comandas) |
| `EXCLUIR`   | Excluir, ativar, inativar, estornar comanda fechada, cancelar compra |

- Os módulos e as ações de cada um estão em `domain/Modulo.java`. Módulo novo: inclua-o ali e proteja as rotas
  com `@PreAuthorize("hasAuthority('MODULO_ACAO')")`. Um teste falha se uma rota ficar sem permissão.
- O perfil **Administrador** tem sempre acesso total, não pode ser alterado e é o único que gerencia usuários e
  perfis. **Gerente**, **Operador** e **Garçom** vêm prontos e podem ser editados.
- O login de um garçom é ligado ao cadastro dele em **Cadastros > Usuários** (`garcomId`). Sem `COMANDAS_FECHAR`, as
  comandas que ele abre saem no nome dele e o garçom de uma comanda não pode ser trocado.
- Alguns módulos usam dados de outros: quem atende lista os produtos mesmo sem acesso ao cadastro deles
  (`security/ConsultaCompartilhada.java`).

O perfil e as permissões são lidos do banco a cada requisição, então inativar um usuário, trocar ou alterar o
perfil dele vale na hora, sem esperar o token expirar.

Ninguém consegue inativar a si mesmo ou tirar o próprio perfil de
administrador, e o sistema sempre mantém pelo menos um administrador ativo.

## Modelo

- **Categoria** (tipo de produto): nome único.
- **Fornecedor**: CNPJ opcional e único. Ao ser excluído com produtos vinculados ou compras registradas, é apenas inativado.
- **Produto**: SKU único (gravado em maiúsculas), unidade, preços, estoque mínimo e ideal, e categoria. Pode ter vários
  fornecedores, cada um com o preço e as unidades da embalagem, para comparar o preço por unidade.
  O saldo (`quantidade`) **nunca** é editado diretamente, somente por movimentações.
- **Movimentação**: registro imutável com saldo anterior e posterior.
  Na entrada por compra (`compra`), guarda o fornecedor, a embalagem e o preço pago, que passa a ser o preço
  dele no cadastro do produto.
  A compra pode ser cancelada (`/cancelar`, com `MOVIMENTACOES_EXCLUIR`): fica marcada, sai do relatório de compras, uma
  `SAIDA` de estorno acerta o saldo, e o custo e o preço do fornecedor voltam se ninguém os mudou depois.
  - `ENTRADA`: soma ao saldo. Se `custoUnitario` vier preenchido, atualiza o preço de custo do produto.
  - `SAIDA`: subtrai do saldo. Recusa a saída se o saldo for insuficiente.
  - `AJUSTE`: `quantidade` passa a ser o novo saldo (inventário). O campo `observacao` é obrigatório.

- **Comanda**: de mesa ou de balcão. Ao fechar, os itens saem do estoque; a conta pode ter taxa de serviço, desconto e mais de
  uma forma de pagamento. Cancelar uma comanda fechada faz o estorno. Cada venda guarda o preço, o custo e a comissão da
  época: um reajuste não altera o que já foi vendido.
- **Garçom**: salário fixo opcional, comissão padrão e, se houver, porcentagem própria por turno e por dia da semana (vale a
  maior das duas). Sem taxa de serviço paga, a comanda não gera comissão. O extrato é mensal: salário + comissões − descontos.
- **Alerta**: aberto quando o produto se aproxima do estoque mínimo. Aparece no login, na frequência escolhida.

A linha do produto é travada (`SELECT ... FOR UPDATE`) durante a movimentação, então duas saídas simultâneas não deixam o saldo errado.

## Endpoints

Todas exigem o token, menos `POST /api/avisos-estoque/confirmar-link`. A lista completa, com os campos, está no Swagger.

### Usuário, usuários e perfis

| Método         | Rota                       | Descrição                                                |
|----------------|----------------------------|----------------------------------------------------------|
| GET            | `/api/auth/me`             | Dados e permissões do usuário logado                     |
| GET/POST       | `/api/usuarios`            | Lista e cria (ADMIN)                                     |
| GET/PUT        | `/api/usuarios/{id}`       | Detalhe; altera nome, e-mail, perfil e situação (ADMIN)  |
| PATCH          | `/api/usuarios/{id}/senha` | Define uma senha provisória (ADMIN)                      |
| GET            | `/api/usuarios/verificacao` | Ids de quem usa a verificação em duas etapas (ADMIN)    |
| DELETE         | `/api/usuarios/{id}/verificacao` | Remove a de quem perdeu ou trocou o celular (ADMIN) |
| PUT            | `/api/auth/modo-escuro`    | Grava o modo escuro ou claro do usuário logado           |
| GET            | `/api/auth/verificacao`    | Se o usuário logado usa a verificação                    |
| GET/POST       | `/api/perfis`              | Lista e cria perfis de acesso (ADMIN)                    |
| GET            | `/api/perfis/modulos`      | Módulos e ações que podem ser liberados (ADMIN)          |
| GET/PUT/DELETE | `/api/perfis/{id}`         | Detalhe, altera e exclui (409 se houver usuários) (ADMIN)|

### Atendimento

| Método | Rota                                       | Descrição                                                          |
|--------|--------------------------------------------|--------------------------------------------------------------------|
| GET    | `/api/comandas`                            | Histórico. Filtros: `status`, `tipo`, `numero`, `dataInicio`, `dataFim` |
| GET    | `/api/comandas/abertas`                    | Comandas abertas                                                   |
| GET    | `/api/comandas/garcons`                    | Garçons ativos, para escolher ao abrir                             |
| GET    | `/api/garcons/meu-extrato`                 | Extrato do garçom ligado ao usuário logado. Filtro: `mes` (AAAA-MM) |
| POST   | `/api/comandas`                            | Abre uma comanda de mesa                                           |
| POST   | `/api/comandas/balcao`                     | Venda de balcão                                                    |
| GET/PUT| `/api/comandas/{id}`                       | Detalhe e atualização                                              |
| POST   | `/api/comandas/{id}/atendimento`           | Registra que a mesa foi atendida                                   |
| POST/DELETE | `/api/comandas/{id}/solicitacao-fechamento` | Pede o fechamento da conta; desfaz o pedido                  |
| GET    | `/api/comandas/solicitacoes-fechamento`    | Contas à espera do fechamento (com `COMANDAS_FECHAR`)              |
| POST   | `/api/comandas/{id}/itens`                 | Lança um item                                                      |
| POST   | `/api/comandas/{id}/itens/{itemId}/quantidade` | Altera a quantidade                                            |
| DELETE | `/api/comandas/{id}/itens/{itemId}`        | Cancela o item                                                     |
| POST   | `/api/comandas/{id}/fechar` \| `/cancelar` | Fecha a conta; cancela ou estorna                                  |

### Estoque e alertas

| Método   | Rota                                   | Descrição                                               |
|----------|----------------------------------------|---------------------------------------------------------|
| GET      | `/api/movimentacoes`                   | Filtros: `produtoId`, `tipo`, `dataInicio`, `dataFim`   |
| GET      | `/api/movimentacoes/agrupadas`         | Somadas por dia, produto e tipo, com os mesmos filtros  |
| GET      | `/api/movimentacoes/{id}`              | Detalhe                                                 |
| POST     | `/api/movimentacoes`                   | Registra ENTRADA, SAIDA ou AJUSTE                       |
| POST     | `/api/movimentacoes/{id}/cancelar`     | Cancela uma compra                                      |
| GET      | `/api/alertas`                         | Filtros: `busca`, `importancia`, `situacao`, `ativo`    |
| GET      | `/api/alertas/pendentes`               | Os que devem aparecer no login                          |
| POST     | `/api/alertas/exibidos` \| `/descartar` \| `/{id}/restaurar` | Situação dos alertas para o usuário  |
| PATCH    | `/api/alertas/{id}`                    | Liga, desliga e muda a frequência                       |
| GET/PUT  | `/api/avisos-estoque/preferencias`     | Avisos por e-mail do usuário                            |
| POST     | `/api/avisos-estoque/preferencias/teste` | Envia uma mensagem de teste                           |
| GET      | `/api/avisos-estoque/pendente`         | Aviso aguardando confirmação                            |
| POST     | `/api/avisos-estoque/confirmar` \| `/confirmar-link` | Confirma o recebimento, logado ou pelo link do e-mail |

### Cadastros

| Método         | Rota                                          | Descrição                                          |
|----------------|-----------------------------------------------|----------------------------------------------------|
| GET/POST       | `/api/produtos`                               | Lista (`busca`, `categoriaId`, `fornecedorId`, `ativo`, `abaixoDoMinimo`) e cria. `estoqueInicial` gera uma ENTRADA |
| GET            | `/api/produtos/reposicao`                     | Produtos no estoque mínimo ou abaixo               |
| GET/PUT        | `/api/produtos/{id}`                          | Detalhe e atualização do cadastro                  |
| PATCH          | `/api/produtos/{id}/ativar` \| `/inativar`    | Ativa ou inativa                                   |
| GET/POST       | `/api/categorias`                             | Lista e cria                                       |
| GET/PUT/DELETE | `/api/categorias/{id}`                        | Detalhe, atualiza e exclui (409 se houver produtos)|
| GET/POST       | `/api/fornecedores`                           | Lista paginada e cria                              |
| GET/PUT/DELETE | `/api/fornecedores/{id}`                      | Detalhe, atualiza e exclui                         |
| PATCH          | `/api/fornecedores/{id}/ativar` \| `/inativar`| Ativa ou inativa                                   |
| GET/POST       | `/api/garcons`                                | Lista e cria                                       |
| GET/PUT        | `/api/garcons/{id}`                           | Detalhe e atualização                              |
| PATCH          | `/api/garcons/{id}/ativar` \| `/inativar`     | Ativa ou inativa                                   |
| GET            | `/api/garcons/{id}/extrato?mes=2026-12`       | Salário, comissões e descontos do mês              |
| GET/POST       | `/api/garcons/{id}/descontos`                 | Lista e lança descontos                            |
| POST           | `/api/garcons/{id}/descontos/{descontoId}/cancelar` | Cancela um desconto                          |

### Resumo e relatórios

| Método | Rota                               | Descrição                                                                 |
|--------|------------------------------------|---------------------------------------------------------------------------|
| GET    | `/api/dashboard/resumo`            | Total de produtos, abaixo do mínimo, valor em estoque, movimentações hoje |
| GET    | `/api/relatorios/vendas`           | Faturamento, ticket médio e taxa de serviço                               |
| GET    | `/api/relatorios/produtos-vendidos`| Mais vendidos                                                             |
| GET    | `/api/relatorios/estoque`          | Posição do estoque. Filtros: `categoriaId`, `somenteAbaixoDoMinimo`        |
| GET    | `/api/relatorios/compras`          | Compras, com filtro opcional por `fornecedorId`                           |
| GET    | `/api/relatorios/cancelamentos`    | Cancelamentos e ajustes                                                   |

Os relatórios, menos o de estoque, exigem `dataInicio` e `dataFim`.

### Paginação e erros

Paginação: `?page=0&size=20&sort=nome,asc`. Resposta:

```json
{ "content": [...], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }
```

Erros seguem a RFC 9457 (`application/problem+json`). Erros de validação trazem `campos`:

```json
{ "status": 400, "title": "Dados inválidos", "detail": "Um ou mais campos estão inválidos.",
  "campos": { "sku": "SKU é obrigatório" } }
```

| Status | Quando                                                   |
|--------|----------------------------------------------------------|
| 400    | Validação ou JSON inválido                               |
| 401    | Sem token, token inválido/expirado ou usuário inativo |
| 403    | O perfil do usuário não permite a operação               |
| 404    | Registro não encontrado                                  |
| 409    | Duplicidade (SKU, CNPJ, nome) ou edição concorrente      |
| 422    | Regra de negócio (estoque insuficiente, produto inativo) |

A coleção do Bruno (`bruno/`) tem exemplos prontos.

## Estrutura

```
src/main/java/br/com/estoque
├── config/        CORS, OpenAPI e tarefas agendadas
├── security/      Spring Security, tokens e usuários do Keycloak
├── controller/    Endpoints REST
├── domain/        Entidades JPA e enums
├── dto/           Records de entrada e saída
├── exception/     Exceções e tratamento de erros
├── repository/    Spring Data JPA
└── service/       Regras de negócio
src/main/resources/db/migration   Migrações Flyway

backup/      Backup diário dos bancos
bruno/       Coleção de requisições
keycloak/    Configuração do realm, tema das telas de login e modelo de e-mail
postman/     Coleção do Postman
rede/        HTTPS para os aparelhos da rede
servico/     Início da API com o Windows
```
