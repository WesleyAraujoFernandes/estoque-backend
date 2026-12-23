# Controle de Estoque — Backend

API REST em **Spring Boot 4.1** (Java 21) com **PostgreSQL 17** e migrações **Flyway**.
O frontend (Angular 20 + Tailwind) vai consumir esta API.

## Como rodar

Pré-requisitos: JDK 21, Maven 3.9+ e Docker.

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
| `DB_URL`       | `jdbc:postgresql://localhost:5432/estoque` |
| `DB_USER`      | `estoque`                                  |
| `DB_PASSWORD`  | `estoque`                                  |
| `CORS_ORIGINS` | `http://localhost:4200` (vírgula separa)   |
| `PORT`         | `8080`                                     |
| `JWT_SECRET`   | chave de desenvolvimento (**troque em produção**, mín. 32 caracteres) |
| `JWT_EXPIRACAO_MINUTOS` | `480` (8 horas)                   |
| `ADMIN_EMAIL`  | `admin@estoque.local`                      |
| `KEYCLOAK_URL` | `http://localhost:8091`                    |
| `KEYCLOAK_REALM` | `estoque-realm`                          |
| `KEYCLOAK_CLIENT_SECRET` | lida de `keycloak.properties`    |
| `ADMIN_SENHA`  | `admin123`                                 |

## Autenticação e autorização

O login é feito no **Keycloak**, com **OAuth2** (Authorization Code com PKCE). A API não recebe senhas:
ela só confere o token enviado em cada chamada (assinatura, validade, emissor e destinatário `estoque-api`).

```
Authorization: Bearer <token>
```

- **Keycloak:** guarda a senha, faz o login e bloqueia por alguns minutos depois de 5 senhas erradas.
- **Sistema:** guarda nome, e-mail, perfil e situação. O cadastro continua em `/api/usuarios` e é repetido
  no Keycloak; `usuario.keycloak_id` liga os dois. Uma conta do realm sem cadastro aqui não entra.
- **Token:** vale 5 minutos e é renovado pelo frontend. A sessão termina após 8 horas sem uso ou 12 no total.

### Configurar o Keycloak

Com o Keycloak no ar (contêiner `keycloak-estoque`, porta 8091) e o Node instalado:

```bash
node keycloak/configurar.js
```

O script cria ou corrige o realm e os clientes, e pode ser repetido. A chave que o backend usa para cadastrar
usuários fica em `keycloak.properties`, fora do Git; em produção, use `KEYCLOAK_CLIENT_SECRET`.
Para ligar o "Esqueci minha senha", execute-o com `MAIL_HOST`, `MAIL_USERNAME` e `MAIL_PASSWORD`.

Ao subir, a API leva para o Keycloak os usuários que ainda não estão lá. O administrador entra com `ADMIN_EMAIL` e
`ADMIN_SENHA` e cria outra senha no primeiro acesso; os demais dependem de um ADMIN definir uma senha provisória.

### Login antigo (transição)

`POST /api/auth/login` (e-mail e senha, token próprio de 8 horas) ainda funciona e é usado pelas coleções Bruno e
Postman. Será removido depois que o login pelo Keycloak estiver validado.

### Perfis

| Ação                                                         | ADMIN | GERENTE | OPERADOR |
|--------------------------------------------------------------|:-----:|:-------:|:--------:|
| Consultar categorias, fornecedores, produtos, movimentações e painel | ✔ | ✔ | ✔ |
| Registrar movimentações (entrada, saída, ajuste)             | ✔     | ✔       | ✔        |
| Cadastrar, alterar e excluir categorias e fornecedores       | ✔     | ✔       |          |
| Cadastrar, alterar, ativar e inativar produtos               | ✔     | ✔       |          |
| Gerenciar usuários                                           | ✔     |         |          |

As regras ficam nos próprios controllers, com `@PreAuthorize`. O perfil é lido do banco a cada
requisição, então inativar um usuário ou trocar o perfil dele vale na hora, sem esperar o token expirar.

Ninguém consegue inativar a si mesmo ou tirar o próprio perfil de
ADMIN, e o sistema sempre mantém pelo menos um ADMIN ativo.

## Modelo

- **Categoria**: nome único.
- **Fornecedor**: CNPJ opcional e único. Ao ser excluído com produtos vinculados, é apenas inativado.
- **Produto**: SKU único (gravado em maiúsculas), unidade, preços, estoque mínimo, categoria e fornecedor.
  O saldo (`quantidade`) **nunca** é editado diretamente, somente por movimentações.
- **Movimentação**: registro imutável com saldo anterior e posterior.
  - `ENTRADA`: soma ao saldo. Se `custoUnitario` vier preenchido, atualiza o preço de custo do produto.
  - `SAIDA`: subtrai do saldo. Recusa a saída se o saldo for insuficiente.
  - `AJUSTE`: `quantidade` passa a ser o novo saldo (inventário). O campo `observacao` é obrigatório.

A linha do produto é travada (`SELECT ... FOR UPDATE`) durante a movimentação, então duas saídas simultâneas não deixam o saldo errado.

## Endpoints

| Método | Rota                                 | Descrição                                              |
|--------|--------------------------------------|--------------------------------------------------------|
| POST   | `/api/auth/login`                    | Login antigo (público), em transição                   |
| GET    | `/api/auth/me`                       | Dados do usuário logado                                |
| PATCH  | `/api/auth/senha`                    | Troca a própria senha (`senhaAtual`, `novaSenha`)      |
| GET    | `/api/usuarios`                      | Lista usuários (ADMIN)                                 |
| GET/POST/PUT | `/api/usuarios/{id}`           | Detalhe, cria e atualiza nome, e-mail, perfil e ativo (ADMIN) |
| PATCH  | `/api/usuarios/{id}/senha`           | Define nova senha para o usuário (ADMIN)               |
| GET    | `/api/categorias`                    | Lista todas                                            |
| GET    | `/api/categorias/{id}`               | Detalhe                                                |
| POST   | `/api/categorias`                    | Cria                                                   |
| PUT    | `/api/categorias/{id}`               | Atualiza                                               |
| DELETE | `/api/categorias/{id}`               | Exclui (409 se houver produtos)                        |
| GET    | `/api/fornecedores?nome=`            | Lista paginada                                         |
| GET/POST/PUT/DELETE | `/api/fornecedores/{id}` | CRUD                                                   |
| GET    | `/api/produtos`                      | Filtros: `busca`, `categoriaId`, `fornecedorId`, `ativo`, `abaixoDoMinimo` |
| GET    | `/api/produtos/{id}`                 | Detalhe                                                |
| POST   | `/api/produtos`                      | Cria (`estoqueInicial` opcional gera ENTRADA)          |
| PUT    | `/api/produtos/{id}`                 | Atualiza o cadastro                                    |
| PATCH  | `/api/produtos/{id}/ativar` \| `/inativar` | Ativa ou inativa                                 |
| GET    | `/api/movimentacoes`                 | Filtros: `produtoId`, `tipo`, `dataInicio`, `dataFim`  |
| POST   | `/api/movimentacoes`                 | Registra ENTRADA, SAIDA ou AJUSTE                      |
| GET    | `/api/dashboard/resumo`              | Total de produtos, abaixo do mínimo, valor em estoque, movimentações hoje |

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
| 401    | Sem token, token inválido/expirado, login errado ou usuário inativo |
| 403    | O perfil do usuário não permite a operação               |
| 404    | Registro não encontrado                                  |
| 409    | Duplicidade (SKU, CNPJ, nome) ou edição concorrente      |
| 422    | Regra de negócio (estoque insuficiente, produto inativo) |

Veja `api.http` para exemplos prontos.

## Estrutura

```
src/main/java/br/com/estoque
├── config/        CORS e OpenAPI
├── security/      Spring Security, tokens e usuários do Keycloak
├── controller/    Endpoints REST
├── domain/        Entidades JPA e enums
├── dto/           Records de request/response
├── exception/     Exceções e handler global
├── repository/    Spring Data JPA
└── service/       Regras de negócio
src/main/resources/db/migration   Scripts Flyway
```

## Próximos passos

- Frontend Angular 20 + Tailwind
- Testes de integração com Testcontainers
#   e s t o q u e - b a c k e n d  
 