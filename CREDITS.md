# Créditos

## Exercícios: free-exercise-db
- Fonte: [github.com/yuhonas/free-exercise-db](https://github.com/yuhonas/free-exercise-db), derivado de wrkout/exercises.json. Os dados (nomes, músculos, equipamento) estão sob a Unlicense (domínio público).
- **Fotos:** a Unlicense não cobre as imagens. O mantenedor do wrkout/exercises.json diz que elas foram tiradas da internet e que ele não tem os direitos ("would advise against using them in comercial projects"); há issues abertas sobre isso (yuhonas/free-exercise-db#13, wrkout/exercises.json#305). As fotos em pixel do app são derivadas delas e **não** são domínio público: servem ao uso pessoal e precisam ser trocadas por imagens próprias antes de uma versão na Play.
- Usado em:
  - `app/src/main/assets/exercises_catalog.json` (nomes, músculos, equipamento), gerado por `tools/exercises/build_catalog.py`;
  - `app/src/main/assets/exercise_frames/` (fotos de início e fim do movimento em pixel), gerado por `tools/exercises/build_photos.py`.
- Nomes em português: traduzidos à mão em `tools/exercises/names_pt.json`; os marcados com `"auto_translated": true` (nenhum hoje) saem de regras e aguardam revisão.
- O wger (CC-BY-SA 4.0) **não** é usado.

## Arte
- Moeda do ícone, bichinho e ícones em pixel: desenho original do projeto (`tools/gen_icon.py`, `tools/avatar/`).
