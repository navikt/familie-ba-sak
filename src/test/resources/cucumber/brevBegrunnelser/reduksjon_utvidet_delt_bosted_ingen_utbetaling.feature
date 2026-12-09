# language: no
# encoding: UTF-8

Egenskap: Brevbegrunnelser ved reduksjon fra utvidet når barna har delt bosted uten utbetaling

  Bakgrunn:
    Gitt følgende fagsaker
      | FagsakId | Fagsaktype |
      | 1        | NORMAL     |

    Gitt følgende behandlinger
      | BehandlingId | FagsakId | ForrigeBehandlingId | Behandlingsresultat | Behandlingsårsak | Skal behandles automatisk | Behandlingskategori |
      | 1            | 1        |                     | DELVIS_INNVILGET    | SØKNAD           | Nei                       | NASJONAL            |

    Og følgende persongrunnlag
      | BehandlingId | AktørId | Persontype | Fødselsdato |
      | 1            | 1       | SØKER      | 01.01.1990  |
      | 1            | 2       | BARN       | 01.01.2016  |
      | 1            | 3       | BARN       | 01.01.2019  |

  Scenario: Barna skal flettes inn i reduksjonsbegrunnelsen og brevperioden selv om annen forelder får hele ordinær pga delt bosted
    Og dagens dato er 08.12.2026
    Og lag personresultater for behandling 1

    Og legg til nye vilkårresultater for behandling 1
      | AktørId | Vilkår                        | Utdypende vilkår | Fra dato   | Til dato   | Resultat | Er eksplisitt avslag | Vurderes etter   |
      | 1       | LOVLIG_OPPHOLD,BOSATT_I_RIKET |                  | 01.01.2016 |            | OPPFYLT  | Nei                  | NASJONALE_REGLER |
      | 1       | UTVIDET_BARNETRYGD            |                  | 15.06.2026 | 15.09.2026 | OPPFYLT  | Nei                  |                  |

      | 2       | GIFT_PARTNERSKAP              |                  | 01.01.2016 |            | OPPFYLT  | Nei                  |                  |
      | 2       | UNDER_18_ÅR                   |                  | 01.01.2016 | 31.12.2033 | OPPFYLT  | Nei                  |                  |
      | 2       | BOSATT_I_RIKET,LOVLIG_OPPHOLD |                  | 01.01.2016 |            | OPPFYLT  | Nei                  | NASJONALE_REGLER |
      | 2       | BOR_MED_SØKER                 | DELT_BOSTED      | 15.06.2026 |            | OPPFYLT  | Nei                  | NASJONALE_REGLER |

      | 3       | GIFT_PARTNERSKAP              |                  | 01.01.2019 |            | OPPFYLT  | Nei                  |                  |
      | 3       | UNDER_18_ÅR                   |                  | 01.01.2019 | 31.12.2036 | OPPFYLT  | Nei                  |                  |
      | 3       | BOSATT_I_RIKET,LOVLIG_OPPHOLD |                  | 01.01.2019 |            | OPPFYLT  | Nei                  | NASJONALE_REGLER |
      | 3       | BOR_MED_SØKER                 | DELT_BOSTED      | 15.06.2026 |            | OPPFYLT  | Nei                  | NASJONALE_REGLER |

    Og med endrede utbetalinger
      | AktørId | BehandlingId | Fra dato   | Til dato   | Årsak       | Prosent | Søknadstidspunkt | Avtaletidspunkt delt bosted |
      | 2, 3    | 1            | 01.07.2026 | 31.10.2026 | DELT_BOSTED | 0       | 01.11.2026       | 15.06.2026                  |

    Og med andeler tilkjent ytelse
      | AktørId | BehandlingId | Fra dato   | Til dato   | Beløp | Ytelse type        | Prosent | Sats |
      | 1       | 1            | 01.07.2026 | 30.09.2026 | 1286  | UTVIDET_BARNETRYGD | 50      | 2572 |
      | 2       | 1            | 01.07.2026 | 31.10.2026 | 0     | ORDINÆR_BARNETRYGD | 0       | 2012 |
      | 2       | 1            | 01.11.2026 | 31.12.2033 | 1006  | ORDINÆR_BARNETRYGD | 50      | 2012 |
      | 3       | 1            | 01.07.2026 | 31.10.2026 | 0     | ORDINÆR_BARNETRYGD | 0       | 2012 |
      | 3       | 1            | 01.11.2026 | 31.12.2036 | 1006  | ORDINÆR_BARNETRYGD | 50      | 2012 |

    Når vedtaksperiodene genereres for behandling 1

    Så forvent at følgende begrunnelser er gyldige
      | Fra dato   | Til dato   | VedtaksperiodeType | Regelverk Gyldige begrunnelser | Gyldige begrunnelser                                                        | Ugyldige begrunnelser |
      | 01.10.2026 | 31.10.2026 | UTBETALING         |                                | REDUKSJON_SAMBOER_MER_ENN_12_MÅNEDER, REDUKSJON_SØKER_BER_OM_OPPHØR_UTVIDET |                       |

    Og når disse begrunnelsene er valgt for behandling 1
      | Fra dato   | Til dato   | Standardbegrunnelser                 | Eøsbegrunnelser | Fritekster |
      | 01.10.2026 | 31.10.2026 | REDUKSJON_SAMBOER_MER_ENN_12_MÅNEDER |                 |            |

    Så forvent følgende brevbegrunnelser i rekkefølge for behandling 1 i periode 01.10.2026 til 31.10.2026
      | Begrunnelse                          | Type     | Gjelder søker | Barnas fødselsdatoer | Antall barn | Måned og år begrunnelsen gjelder for | Målform | Beløp | Søknadstidspunkt | Søkers rett til utvidet | Avtaletidspunkt delt bosted |
      | REDUKSJON_SAMBOER_MER_ENN_12_MÅNEDER | STANDARD | Ja            | 01.01.16 og 01.01.19 | 2           | september 2026                       |         | 0     |                  | SØKER_HAR_IKKE_RETT     |                             |

    Så forvent følgende brevperioder for behandling 1
      | Brevperiodetype | Fra dato     | Til dato        | Beløp | Antall barn med utbetaling | Barnas fødselsdager  | Du eller institusjonen |
      | UTBETALING      | oktober 2026 | til oktober 2026 | 0     | 2                          | 01.01.16 og 01.01.19 | du                     |
