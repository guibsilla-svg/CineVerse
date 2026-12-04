# CineVerso Intelligence

## Objetivo
Personalizar a descoberta de filmes e séries com base no comportamento real registrado localmente no CineVerso.

## Princípios
- O histórico e o perfil permanecem no aparelho.
- O TMDB é usado somente como catálogo e fonte de metadados.
- Nenhum serviço pago ou IA remota é requisito.
- O motor é determinístico, explicável e pode ser testado sem rede.
- A Minha Lista e as telas existentes continuam sendo a fonte de verdade do progresso.

## Arquitetura
- `intelligence/CineVersoIntelligence.kt`: perfil de gosto, pesos por gênero separados por tipo de mídia, pontuação, diversidade e justificativas.
- `data/TmdbClient.kt`: fornece os IDs de gêneros e os metadados públicos necessários para ordenar candidatos.
- `MainActivity.kt`: apresenta a seção Intelligence e solicita candidatos ao TMDB; a lógica de pontuação fica fora da interface.
- Room: fornece os títulos já salvos; esta etapa não altera o esquema nem exige migração.

## Sinais utilizados
1. Nota pessoal (0–10) ou avaliação legada (1–5).
2. Títulos marcados como assistidos.
3. Favoritos.
4. Gêneros associados aos títulos da coleção, incluindo IDs oficiais do TMDB nos novos itens.
5. Palavras-tema extraídas localmente dos títulos e sinopses, para aproveitar também os itens antigos que ainda não possuem gêneros armazenados.
6. Preferência entre filmes e séries.
7. Nota e popularidade do TMDB como critérios auxiliares de qualidade e descoberta.

## Pontuação inicial
Com perfil suficiente: afinidade de gênero (45%), temas recorrentes (8%), década (15%), qualidade ajustada pela quantidade de votos (24%), popularidade (8%) e pequeno ajuste de formato preferido. Quando os títulos antigos não possuem gêneros, temas textuais e décadas assumem o peso principal. Sem sinais suficientes, a ordenação usa qualidade e popularidade, sem fingir conhecer o gosto do usuário; a interface identifica essa pontuação como relevância, não como afinidade personalizada.

Os títulos já existentes na coleção são removidos dos resultados. Filmes e séries usam pesos de gênero independentes, pois os catálogos de IDs do TMDB são distintos. O ranking remove duplicatas de título/tipo/ano e aplica uma seleção diversificada: limita a repetição do gênero dominante quando há alternativas e equilibra filmes e séries quando ambos estão disponíveis. Cada recomendação recebe até dois motivos legíveis, com nomes de gêneros em português.

## Etapas de evolução
### Etapa 1 — Base e recomendações personalizadas
- Motor local de perfil e ranking.
- IDs oficiais de gênero do TMDB.
- Seção Intelligence com recomendações e motivos.
- Sem alteração de banco.

### Etapa 2 — Perfil cinematográfico
- Preferência por décadas já incorporada ao motor local.
- Preferências por gênero, década, idioma e país.
- Atores e diretores recorrentes, obtidos sob demanda do TMDB a partir de até seis títulos relevantes.
- Idiomas originais e países de origem recorrentes, extraídos dos mesmos títulos.
- Metadados de perfil armazenados em cache local nas preferências do app; não são enviados como histórico pessoal.
- Descoberta usa filtros oficiais do TMDB para gênero, idioma, país, elenco e equipe. Quando a interseção fica restritiva, relaxa primeiro elenco/equipe, depois idioma/país e preserva o gênero antes de recorrer às tendências.
- Separar afinidade forte, afinidade emergente e descoberta.

### Etapa 3 — Aprendizado de feedback
- Ações explícitas: gostei, não é para mim e já conheço.
- Feedback persistido localmente em preferências do aplicativo, separado do banco da Minha Lista.
- Gostei aumenta a pontuação daquele candidato e acrescenta sinais locais de gênero, tema e década para encontrar títulos semelhantes. Não é para mim retira o candidato e também reduz a pontuação de recomendações semelhantes por gênero, tema e década, com penalidade limitada para não anular sinais positivos independentes. Todos esses sinais negativos são isolados por tipo de mídia, evitando contaminação entre filmes e séries. Já conheço retira somente aquele candidato. As três escolhas podem ser desfeitas pelo próprio botão, sem alterar a Minha Lista. Metadados mínimos dos títulos marcados como gostei ou não é para mim são guardados localmente como snapshots para manter o aprendizado entre sessões e páginas diferentes do TMDB; o histórico é limitado aos 300 sinais mais recentes. Os sinais derivados são calculados localmente a partir dos candidatos presentes na sessão de descoberta.
- Recalcular recomendações sem sobrescrever avaliações ou status da Minha Lista.

### Etapa 4 — Diversidade, robustez e descoberta contextual
- Separação de afinidade de gênero, temas textuais e décadas para os catálogos de filmes e séries. Sinais positivos de um filme não elevam recomendações de séries (e vice-versa); a indicação de personalização e a fórmula de pontuação também exigem sinais efetivos no tipo do candidato, evitando que um perfil forte em filmes rotule séries como personalizadas sem evidência. Perfis legados sem mapas por tipo mantêm fallback compatível.
- Deduplicação por tipo, título normalizado e ano.
- Diversidade com limite de repetição considerando todos os gêneros de cada título, penalidade gradual para combinações já recorrentes e equilíbrio entre filmes/séries; contagens de gênero permanecem isoladas por catálogo.
- Feedback reversível diretamente nos cartões.
- Filtros locais na tela Intelligence para alternar todos os resultados, somente filmes, somente séries ou somente títulos com afinidade personalizada; filtros não fazem novas chamadas ao TMDB.
- Estados vazios distinguem perfil ainda insuficiente de catálogo sem novas combinações.
- Busca TMDB com relaxamento progressivo de filtros, mantendo gênero como sinal prioritário.

### Etapa 5 — Descoberta contextual
- Recomendações por intenção e contexto.
- Explicações mais específicas, sempre ligadas a sinais verificáveis.
- Integração gradual à Home, sem substituir a navegação atual antes de validação.


### Etapa 6 — Filtros de exploração
- Filtros locais combináveis para filmes/séries, afinidade personalizada, nota TMDB mínima de 7,0 e lançamentos de 2020 em diante.
- Esses filtros operam sobre o conjunto já carregado: não disparam novas consultas nem alteram o ranking-base.
- Os filtros de nota e período são critérios explícitos de exploração, não sinais de gosto aprendidos; a nota continua sendo exclusivamente a do TMDB.
- A lista mantém a separação entre afinidade personalizada e relevância geral quando o perfil ainda não tem sinais suficientes.

## Proteções
- Não alterar status, progresso de episódios, notas ou favoritos automaticamente.
- Não criar duplicatas na coleção.
- Não enviar dados pessoais do histórico para a API.
- Não realizar migração Room até existir um requisito de persistência novo e claro.

### Etapa 7 — Robustez do ranking
- Deduplicação preventiva por tipo de mídia + ID TMDB antes da pontuação, evitando cards repetidos quando a API retorna payloads duplicados com títulos/metadados alternativos.
- Exclusão exata e reversível de candidatos marcados como Já conheço ou Não é para mim.
- Cobertura automatizada para limite de resultados, faixa de pontuação, validação de título/pôster, exclusão de itens já salvos por tipo, feedback negativo/positivo e duplicatas de ID.


### Etapa 8 — Diversidade refinada
- A seleção considera todos os gêneros associados a cada candidato, não apenas o primeiro gênero retornado pelo TMDB.
- A repetição de combinações de gênero recebe penalidade gradual e o limite de repetição é aplicado por tipo de mídia.
- Cobertura automatizada para diversidade com gêneros secundários e separação das contagens entre filmes e séries.

- Empates de pontuação e popularidade usam desempate estável por título normalizado, tipo e ID TMDB, evitando variações de ordem quando a API devolve candidatos em sequência diferente.


### Etapa 9 — Robustez em catálogos restritos
- A diversidade prioriza gêneros e formatos menos repetidos e só relaxa o limite quando todo o catálogo candidato está concentrado em um único gênero.
- Quando há gêneros alternativos, o teto de repetição é preservado mesmo que a lista final fique menor que o limite solicitado; isso evita anular a própria diversidade.
- Testes de regressão cobrem tanto catálogos de gênero único quanto catálogos com alternativas.


### Etapa 10 — Controle do aprendizado local
- A tela Intelligence oferece reinicialização explícita dos sinais de feedback (Gostei, Não é para mim e Já conheço), com confirmação.
- A limpeza remove somente os dados locais de feedback e snapshots do Intelligence; Minha Lista, avaliações, favoritos e progresso permanecem intactos.


### Etapa 11 — Usabilidade dos filtros
- Adicionado comando Limpar filtros, exibido somente quando há filtros ativos, para restaurar Todos e desligar afinidade, nota 7+ e período 2020+ em um toque.
- A ação é local e não dispara novas consultas ao TMDB.


### Etapa 12 — Diversidade isolada por catálogo
- A detecção de gêneros alternativos passa a ser independente para filmes e séries, respeitando os catálogos distintos do TMDB.
- Um catálogo composto por um único gênero pode preencher seu limite sem ser restringido artificialmente por gêneros existentes apenas no outro tipo de mídia.
- Catálogos que realmente possuem alternativas continuam respeitando o teto de repetição por gênero.
- Teste de regressão cobre dois catálogos de gênero único coexistindo na mesma lista.


### Etapa 13 — Compatibilidade dos filtros de pessoas no TMDB
- A descoberta de filmes utiliza os filtros específicos `with_cast` e `with_crew`.
- A descoberta de séries utiliza o filtro unificado `with_people`, compatível com elenco, direção e criadores.
- A remoção progressiva dos filtros pessoais também reconhece `with_people`, preservando o relaxamento gradual da consulta.
- Os parâmetros foram extraídos para uma função pura e receberam testes unitários separados para filmes e séries.

### Etapa 14 — Fallback correto e controle de concorrência das franquias
- O fallback amplo da descoberta remove todos os filtros pessoais, inclusive `with_people` nas séries, mantendo apenas o gênero quando aplicável.
- Teste de regressão verifica que a consulta ampla de séries não conserva filtros de pessoas, idioma ou país.
- A descoberta de franquias limita a quatro consultas simultâneas ao buscar detalhes de filmes e coleções oficiais no TMDB, reduzindo picos de concorrência sem alterar a identificação oficial por coleção.


### Etapa 15 — Cancelamento seguro nas consultas de franquias
- As consultas limitadas pelo semáforo preservam o cancelamento estruturado das coroutines.
- Falhas comuns de rede continuam isoladas por consulta, mas `CancellationException` é propagada para interromper corretamente o trabalho cancelado.
- O semáforo é liberado em `finally`, inclusive em cancelamentos e falhas.


### Etapa 16 — Cancelamento seguro na interface de franquias
- As rotinas que identificam franquias ausentes e carregam coleções na tela Franquias e em Minha Lista propagam `CancellationException`.
- Falhas comuns de rede permanecem toleradas por item, sem transformar cancelamento de navegação ou descarte da tela em erro silencioso.
- O limite de quatro consultas simultâneas continua aplicado nas buscas concorrentes.


### Etapa 17 — Cancelamento estruturado nas operações assíncronas da interface
- Introduzido `runCatchingCancellable`, equivalente ao tratamento de resultado anterior, mas com propagação explícita de `CancellationException`.
- Aplicado aos pontos de consulta TMDB e tratamento de resultados em MainActivity, incluindo detalhes, trailers, temporadas, catálogo, descoberta, metadados e recomendações.
- Falhas comuns continuam convertidas em `Result.failure` e seguem o fluxo visual já existente; cancelamentos não são convertidos em erros recuperáveis.
- O helper preserva a semântica de sucesso/falha sem alterar dados Room, preferências, status, progresso ou Minha Lista.


### Etapa 18 — Entrada contextual do Intelligence na Home
- Adicionado um cartão de acesso direto ao Intelligence na tela inicial, antes da roleta.
- O cartão apresenta contagens locais de títulos assistidos e avaliados quando disponíveis; sem sinais suficientes, explica de forma breve como o perfil aprende.
- Toque navega diretamente para a tela Intelligence sem chamadas TMDB adicionais, alterações de dados ou mudanças no fluxo da Minha Lista.
- A integração é somente de apresentação e reutiliza o perfil local já calculado em memória.
