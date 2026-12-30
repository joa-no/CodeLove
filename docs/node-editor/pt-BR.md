# CodeLove Node Editor — manual do usuário

[English](README.md) · [Español](es.md)

> Modo experimental. O editor de Lua continua sendo o editor principal. Teste o projeto no Android antes de usar o editor de nós em um jogo.

## Primeiros passos

Crie um projeto ou selecione sua pasta. Crie um novo arquivo Lua pela opção Node Editor, de preferência `main.lua` em um projeto novo. Entre no modo visual pelo cabeçalho, use **+** para adicionar nós e toque em um nó para selecioná-lo. A ferramenta de parâmetros abre um rascunho: o botão de confirmação aplica e X cancela. Desloque a área de trabalho e use a pinça para alterar o zoom.

Portas triangulares representam **execução** (qual ação vem depois); portas circulares representam **dados** (número, texto ou booleano). Conecte o evento às ações na ordem desejada e ligue saídas de dados a entradas compatíveis. Uma entrada desconectada usa seu valor editável. A prévia Lua é somente leitura. Salvar grava Lua e metadados visuais; Play não salva. No main.lua visual da raiz, Play pode executar os nós atuais em uma cópia de execução isolada.

Mantenha a pasta oculta `.codelove/` ao fazer backup. Modificar um Lua criado no Node Editor em outro aplicativo pode invalidar seus nós associados; o Lua real é preservado. Arquivos Lua tradicionais continuam editáveis normalmente. Os metadados de nós não entram na exportação normal do jogo.

## Exemplos progressivos

1. **Olá na tela:** conecte `love.draw` → Desenhar texto. Valor Olá, X=20, Y=20. Execute. O texto aparece a cada quadro.
2. **Contador de toques:** em `love.load`, Criar variável `score` como número 0. Em `love.touchpressed`, Alterar variável `score` para aumentar 1. Em `love.draw`, Desenhar texto com a entrada de valor ligada a Ler variável `score` (número). Salve e execute: cada toque deve aumentar o número.
3. **Imagem e áudio:** coloque `assets/player.png` e `assets/click.ogg` no projeto. Em `love.load`, Carregar imagem (`player`) → Carregar áudio (`click`, Static). Em `love.draw`, Desenhar imagem `player` em (100,100). Em `love.touchpressed`, Controle de áudio na opção Reproduzir, nome `click`. A prévia da janela não é a reprodução do jogo.
4. **Animação:** para uma spritesheet 128×32 com quatro quadros 32×32, carregue a imagem como `sheet` em `love.load` e depois Criar animação `walk`, imagem `sheet`, largura/altura 32, quantidade 4, FPS 8. Toque na imagem para selecionar quadros; a sequência define a ordem, ex.: 2,4,1. Usar primeiros quadros volta ao modo de quantidade. Em `love.update`, Atualizar animação `walk`; em `love.draw`, Desenhar animação `walk` em (100,100). As imagens devem existir no projeto.
5. **Física:** em `love.load`, crie mundo (X=0,Y=500), corpo dinâmico `box` centrado em (100,50), tamanho 32×32, e corpo estático `floor` centrado em (160,220), tamanho 320×20. Em `love.update`, Atualizar física. Em `love.draw`, desenhe retângulo 32×32 e conecte X/Y a operações que subtraem 16 das saídas de posição X/Y do corpo. Desenhe o chão em (0,210), largura 320, altura 20. Adapte à tela. Os corpos de colisão não são desenhados automaticamente; este exemplo desenha uma representação sem rotação. Para rotacionar uma imagem ou animação, conecte a saída do ângulo físico.

## Referência dos nós

**Títulos dos nós:** a operação selecionada aparece na caixa, como Somar (+), Subtrair (-), Maior que (>) e Igual a (==). O catálogo mantém as famílias de operações.

### Eventos

- **`love.load`** — Executa uma vez no início; inicialize recursos e estado.
- **`love.update`** — Executa a cada atualização; a saída numérica `dt` representa o tempo decorrido em segundos. Conecte-a a cálculos executados neste evento, como velocidade × dt.
- **`love.draw`** — Executa a cada quadro renderizado; desenhe o conteúdo visível.
- **`love.keypressed`** — Uma tecla foi pressionada.
- **`love.keyreleased`** — Uma tecla foi solta.
- **`love.mousepressed`** — Um botão do mouse foi pressionado.
- **`love.mousereleased`** — Um botão do mouse foi solto.
- **`love.touchpressed`** — Um toque começou.
- **`love.touchmoved`** — Um toque ativo se moveu.
- **`love.touchreleased`** — Um toque terminou.
- **`love.focus`** — O foco da janela mudou.
- **`love.resize`** — A janela do jogo mudou de tamanho.

### Valores

- **Texto** — Fornece texto literal, ex.: Olá.
- **Número** — Fornece um número, ex.: 32 ou 0,5.
- **Booleano** — Fornece verdadeiro ou falso.

### Variáveis

- **Criar variável** — Cria ou substitui uma variável nomeada do tipo número, texto, booleano ou tabela; conecte à execução.
- **Ler variável** — Fornece o valor atual com o mesmo nome e tipo.
- **Alterar variável** — Aumenta/diminui um número ou inverte um booleano.

Ao duplicar uma tabela, a cópia recebe nome próprio (como player_2) e campos independentes. Uma tabela não pode ser convertida em um tipo escalar nem excluída enquanto houver referências aos seus campos. A referência a uma propriedade conhecida deve usar o tipo declarado.

### Matemática

- **Operação matemática** — Duas entradas numéricas A e B. Selecione +, −, ×, ÷, resto (%) ou potência (^); sai um número. Ex.: 10 + 5 = 15.

**Raiz quadrada** — Números literais devem ser não negativos. Uma entrada calculada negativa retorna zero.

Divisão e resto exigem divisor diferente de zero. A potência deve produzir um resultado real e finito. Cálculos fixos inválidos não podem ser aplicados; cálculos dinâmicos inválidos produzem um erro explícito durante a execução.

### Comparação

- **Comparação** — Compara A e B por igual, diferente, maior, menor, maior/igual ou menor/igual. Igualdade aceita variantes de texto, número e booleano; ordenação exige números. Ex.: 8 > 3 → verdadeiro.

### Lógica

- **E (AND)** — Verdadeiro somente se ambas as entradas forem verdadeiras.
- **OU (OR)** — Verdadeiro se pelo menos uma entrada for verdadeira.
- **NÃO (NOT)** — Inverte um booleano.

### Controle de fluxo

- **Se (IF)** — Executa a saída Verdadeiro se a condição for verdadeira e depois Após.
- **Se / Senão** — Executa uma das saídas Verdadeiro/Falso e depois Após.
- **Repetir (FOR)** — Repete o corpo uma quantidade numérica de vezes e depois segue. Não fornece índice; evite contagens excessivas.

### Integração Lua

- **Ler número externo** — Lê um número global ou de módulo, ex.: player.health.
- **Definir número externo** — Atribui um número a uma referência externa existente.
- **Ler texto externo** — Lê texto de uma referência externa.
- **Definir texto externo** — Atribui texto a uma referência externa.
- **Ler booleano externo** — Lê um booleano externo.
- **Definir booleano externo** — Atribui um booleano a uma referência externa.
- **Carregar módulo** — Carrega um módulo via require; use nome pontuado sem .lua.
- **Chamar função** — Chama uma função externa sem argumentos.
- **Chamar função (1 arg.)** — Chama função externa com um argumento de dados; sem saída de retorno.

### Gráficos

- **Definir cor** — Define RGBA de desenho, cada canal 0–1; afeta desenhos seguintes.
- **Cor de fundo** — Define a cor de fundo do jogo (RGBA).
- **Desenhar retângulo** — Desenha retângulo preenchido a partir de X/Y do canto superior esquerdo, largura e altura.
- **Desenhar círculo** — Desenha círculo preenchido pelo centro X/Y e raio.
- **Desenhar linha** — Desenha linha de X1/Y1 a X2/Y2.
- **Desenhar texto** — Desenha um valor como texto em X/Y.
- **Largura da tela** — Fornece a largura atual da tela.
- **Altura da tela** — Fornece a altura atual da tela.

### Imagens

- **Carregar imagem** — Carrega imagem pelo nome e caminho relativo ao projeto; normalmente em love.load. A janela mostra imagens decodificáveis pelo Android.
- **Desenhar imagem** — Desenha a imagem carregada em X/Y, ângulo em graus e escala uniforme (1 = tamanho original).

### Áudio

- **Carregar áudio** — Carrega som pelo nome. Static para efeitos curtos, Stream para músicas; a pré-escuta Android pode aceitar formatos diferentes do LÖVE.
- **Controle de áudio** — Escolha reproduzir/retomar, pausar ou parar um recurso carregado.
- **Repetir áudio** — Define se a reprodução se repete.
- **Volume do áudio** — Define volume de 0 (mudo) a 1 (máximo).

### Tabelas (listas)

- **Criar lista** — Cria uma lista vazia com nome.
- **Adicionar item** — Adiciona número, texto ou booleano ao final.
- **Substituir item** — Substitui item existente pelo índice iniciado em 1 e tipo.
- **Ler item** — Fornece item existente pelo índice iniciado em 1 e tipo esperado.
- **Remover item** — Remove item pelo índice; os seguintes mudam de posição.
- **Quantidade de itens** — Fornece a quantidade de itens.

As posições digitadas ou fornecidas por um nó Número devem ser inteiros positivos. Posições calculadas são arredondadas para baixo (1,9 seleciona o item 1); posições fora da lista continuam produzindo erro.

### Física

- **Criar mundo físico** — Cria o único mundo físico com gravidade X/Y. Y positivo aponta para baixo.
- **Atualizar física** — Avança o mundo; conecte uma vez a love.update.
- **Criar corpo retangular** — Cria retângulo com nome, centro X/Y, largura e altura, dinâmico ou estático. Não desenha automaticamente.
- **Definir velocidade** — Define a velocidade horizontal e vertical do corpo nomeado.
- **Aplicar impulso** — Aplica impulso pontual em X/Y a um corpo dinâmico.
- **Posição X do corpo** — Fornece o X do centro do corpo.
- **Posição Y do corpo** — Fornece o Y do centro do corpo.
- **Ângulo do corpo (graus)** — Fornece a rotação do corpo em graus.
- **Verificar contato** — Fornece se dois corpos nomeados estão em contato agora. Não é evento de colisão.

### Animações

- **Criar animação** — Cria animação de imagem nomeada, largura/altura do quadro, quantidade ou sequência selecionada e FPS. A grade começa no canto superior esquerdo.
- **Atualizar animação** — Avança a animação nomeada; conecte uma vez a love.update.
- **Desenhar animação** — Desenha quadro atual em X/Y, ângulo em graus e escala.

### Depuração

- **Imprimir no console** (`print`) — Envia um valor ao console de execução, não à tela. Use para depurar.

## Limitações importantes

- Somente `love.update` expõe seu argumento (`dt`) como saída de dados. Outros argumentos aparecem no Lua gerado, mas ainda não possuem saídas visuais. Usar `dt` em outro evento bloqueia a prévia, o salvamento e a execução; guarde o resultado do cálculo em uma variável para utilizá-lo em outro evento. Não há filtros específicos de entrada, saída do índice de repetição nem conversão de Lua arbitrário em nós.
- Variáveis e listas nomeadas existem no Lua gerado durante a sessão do jogo, não como armazenamento permanente. Nome e tipo da variável devem coincidir. Variáveis locais não definidas retornam 0, texto vazio ou falso. Listas começam em 1.
- Integração Lua exige referências existentes. Use globais pontuadas como `player.health` ou campos de módulo como `modules.player:stats.health`. Funções recebem zero ou um argumento, sem saída de retorno ou self implícito.
- A física suporta um mundo e corpos retangulares; as prévias ilustram parâmetros literais em vez de executar Box2D. A verificação de contato pode perder colisões breves. Animações usam quadros de tamanho igual em grade, repetem em loop e não possuem atlas irregular, linha do tempo ou eventos de quadros. A sequência personalizada tem limite de 1024 caracteres, com índices positivos únicos. Imagens grandes podem ser reduzidas na prévia; os arquivos do jogo permanecem intactos.
- O suporte de prévia Android para imagem/áudio não é idêntico ao LÖVE. Recursos ausentes, incompatíveis, ambíguos ou dependentes da execução podem não ter prévia. Teste o jogo real e a exportação.
