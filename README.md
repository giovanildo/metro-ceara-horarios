# Arquivo da grade (ramo `arquivo`)

Ramo só de registro, para o gerador de grade (`tools/gerador.py` e `tools/arquivo_grade.py` na
`main`). O app e a lite nunca baixam daqui. Começou em 23/12/2026, em **modo sombra**: a tarefa
`dados-web.yml` monta a grade de cada dia e guarda, mas nada é publicado para os usuários.

| Arquivo | O que é |
|---|---|
| `planos.json` | os planos atuais (dia útil, sábado) e os moldes dos dias especiais (feriado, domingo de ENEM, sábado de ENEM, eleição), com o tempo fixo entre estações de cada sentido |
| `geradas/AAAA-MM-DD.json` | a grade montada para o dia, com o porquê: tipo do dia, notícia ou calendário, plano ou molde usado, horários de corte, linhas paradas |
| `reais/AAAA-MM-DD.zip` | a primeira grade real do dia (do Metrofor ou cópia manual), quando houver; `.json` ao lado diz de onde e de que hora |
| `comparacao.jsonl` | uma linha por dia com grade real: quanto a gerada acertou e o que o gerador aprendeu |

Os 63 primeiros dias de `reais/` (21/10 a 22/12/2026) vieram do histórico do ramo `dados`. O teste
com esse histórico está no relatório "Padrões da grade" do KB: dia útil 99,3% das viagens exatas,
dias especiais com molde 96 a 100%.
