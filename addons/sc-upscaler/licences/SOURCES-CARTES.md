# Sources (consultées le 2026-12-25)

Données factuelles uniquement. Aucun code d'un autre projet n'a été consulté.

| Adresse | Ce qu'elle a fourni |
|---|---|
| https://en.wikipedia.org/wiki/List_of_Nvidia_graphics_processing_units | GFLOPS NVIDIA bureau, portables (fourchettes), Quadro, RTX pro |
| https://en.wikipedia.org/wiki/GeForce_RTX_50_series | GFLOPS des RTX 50 portables (fourchettes selon l'enveloppe) |
| https://en.wikipedia.org/wiki/List_of_AMD_graphics_processing_units | GFLOPS AMD bureau et portables |
| https://en.wikipedia.org/wiki/List_of_AMD_processors_with_3D_graphics | GFLOPS des puces Vega, 660M, 680M ; nombre d'unités |
| https://en.wikipedia.org/wiki/List_of_Intel_graphics_processing_units | Formules de calcul par génération |
| https://en.wikipedia.org/wiki/Intel_Arc | GFLOPS des Arc A et B, bureau et portables |
| https://en.wikipedia.org/wiki/Radeon_RX_9000_series, https://en.wikipedia.org/wiki/Steam_Deck | Téléchargées ; aucun tableau exploité |
| https://opengl.gpuinfo.org/displaycapability.php?name=GL_RENDERER | 2 554 chaînes GL_RENDERER réelles |

Chaînes citées dans des rapports d'utilisateurs, obtenues par les extraits d'une recherche web (pages non ouvertes) :
cinnamon-spices.linuxmint.com/extensions/view/104, francescomecca.eu/blog/2024/2/28/wine-gentoo/,
steamcommunity.com/app/221410/discussions/4/3805027864673507091/, forums.linuxmint.com/viewtopic.php?t=453520.
La même recherche a aussi renvoyé des liens GitHub et openbenchmarking.org : non ouverts.

## Ce qui est approché ou incertain

- NVIDIA bureau : valeurs à la fréquence de base. AMD : première valeur publiée (base ; calcul doublé pour RDNA 3 et 4).
  Les constructeurs ne comptent pas pareil : les GFLOPS ne se comparent bien qu'à l'intérieur d'une génération.
- Portables NVIDIA et AMD : une seule valeur choisie dans une fourchette large (la même puce va du simple au double
  selon le portable). Elle est toujours sous la version de bureau.
- Puces intégrées 610M, 740M à 890M, 8050S, 8060S : calculées d'après le nombre d'unités et une fréquence
  de mémoire estimée, non vérifiées ligne à ligne. RX 9000M : absentes.
- Intel intégré et Apple : ordres de grandeur de mémoire, aucune des pages ci-dessus ne les a fournis.
- Quelques cartes anciennes (GTX 600/700, HD 7000, portables M) : arrondis, parfois de mémoire.
- Seuils, rendements par architecture, PIXELS_PAR_GFLOPS_A_60_IPS (98) et facteur batterie (0,6) :
  choix non mesurés.
- Portables RTX 20 et GTX 10 dont le nom ne dit ni « Laptop » ni « Max-Q » : pris pour des cartes de bureau.
- Arc B370 et B390 (puces intégrées récentes) : absentes de ces sources, rendues INCONNUE.
