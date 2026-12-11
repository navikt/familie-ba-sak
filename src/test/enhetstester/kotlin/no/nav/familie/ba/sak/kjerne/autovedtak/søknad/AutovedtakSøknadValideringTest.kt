package no.nav.familie.ba.sak.kjerne.autovedtak.søknad

import no.nav.familie.ba.sak.common.AutovedtakMåBehandlesManueltFeil
import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.datagenerator.lagAndelTilkjentYtelse
import no.nav.familie.ba.sak.datagenerator.lagBehandling
import no.nav.familie.ba.sak.datagenerator.lagFagsak
import no.nav.familie.ba.sak.datagenerator.lagInfotrygdstønad
import no.nav.familie.ba.sak.datagenerator.lagPerson
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.lagØkonomiSimuleringMottaker
import no.nav.familie.ba.sak.datagenerator.lagØkonomiSimuleringPostering
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.BARN_VILKÅR_BOR_MED_SØKER
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.BARN_VILKÅR_BOSATT_I_RIKET
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.BARN_VILKÅR_LOVLIG_OPPHOLD
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.AutovedtakSøknadMåBehandlesManueltÅrsak.SØKER_VILKÅR_BOSATT_I_RIKET
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandlingsresultat
import no.nav.familie.ba.sak.kjerne.beregning.domene.AndelTilkjentYtelse
import no.nav.familie.ba.sak.kjerne.beregning.domene.YtelseType
import no.nav.familie.ba.sak.kjerne.grunnlag.personopplysninger.PersonType
import no.nav.familie.ba.sak.kjerne.personident.Aktør
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.preutfylling.BegrunnelseForManuellKontrollAvVilkår
import no.nav.familie.kontrakter.ba.infotrygd.Stønad
import no.nav.familie.kontrakter.felles.simulering.PosteringType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class AutovedtakSøknadValideringTest {
    private val fagsak = lagFagsak()
    private val behandling = lagBehandling(fagsak = fagsak)
    private val forrigeBehandling = lagBehandling(fagsak = fagsak)
    private val søker = fagsak.aktør
    private val barnFremstiltKravFor = lagPerson(type = PersonType.BARN).aktør
    private val barnUtenKrav = lagPerson(type = PersonType.BARN).aktør

    @Nested
    inner class ValiderAtVilkårsvurderingErOppfylt {
        @Test
        fun `skal ikke kaste feil når alle vilkår er oppfylt`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurdering(behandling = behandling)

            // Act & Assert
            assertDoesNotThrow { AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, emptyMap()) }
        }

        @Test
        fun `skal kaste feil når et vilkår ikke er oppfylt`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = {
                        setOf(
                            lagPersonResultat(
                                vilkårsvurdering = it,
                                aktør = søker,
                                lagVilkårResultater = { personResultat ->
                                    setOf(lagVilkårResultat(personResultat = personResultat, resultat = Resultat.IKKE_OPPFYLT))
                                },
                            ),
                        )
                    },
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, emptyMap())
                }

            // Assert
            assertThat(feil.message).isEqualTo("Vilkår «Bosatt i riket» for søker er ikke oppfylt.\nSøknaden må behandles manuelt.")
            assertThat(feil.årsaker).containsExactly(SØKER_VILKÅR_BOSATT_I_RIKET)
        }

        @Test
        fun `skal ta med ulike vilkårstyper én gang per person selv med flere perioder`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(behandling = behandling, lagPersonResultater = { vurdering ->
                    setOf(
                        lagPersonResultat(vilkårsvurdering = vurdering, aktør = barnFremstiltKravFor, lagVilkårResultater = { personResultat ->
                            setOf(
                                lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT),
                                lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.BOR_MED_SØKER, resultat = Resultat.IKKE_OPPFYLT),
                                lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.BOR_MED_SØKER, resultat = Resultat.IKKE_OPPFYLT, periodeFom = LocalDate.of(2025, 1, 1)),
                                lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.LOVLIG_OPPHOLD, resultat = Resultat.IKKE_OPPFYLT),
                                lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.BOSATT_I_RIKET, resultat = Resultat.OPPFYLT),
                            )
                        }),
                    )
                })

            // Act
            val fødselsdato = LocalDate.of(2024, 1, 1)
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, mapOf(barnFremstiltKravFor to fødselsdato))
                }

            // Assert
            val forventetBeskrivelse =
                "Vilkår «Bor med søker» for barnet født 01.01.2024 er ikke oppfylt.\n" +
                    "Vilkår «Lovlig opphold» for barnet født 01.01.2024 er ikke oppfylt.\n" +
                    "Søknaden må behandles manuelt."
            assertThat(feil.message).isEqualTo(forventetBeskrivelse)
            assertThat(feil.årsaker).containsExactlyInAnyOrder(BARN_VILKÅR_BOR_MED_SØKER, BARN_VILKÅR_LOVLIG_OPPHOLD)
        }

        @Test
        fun `skal ta med hver beskrivelse én gang selv om flere barn har samme feilede vilkår`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = { vurdering ->
                        setOf(barnFremstiltKravFor, barnUtenKrav)
                            .map { aktør ->
                                lagPersonResultat(
                                    vilkårsvurdering = vurdering,
                                    aktør = aktør,
                                    lagVilkårResultater = { personResultat ->
                                        setOf(
                                            lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT),
                                            lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.BOR_MED_SØKER, resultat = Resultat.IKKE_OPPFYLT),
                                        )
                                    },
                                )
                            }.toSet()
                    },
                )

            // Act
            val fødselsdatoer = mapOf(barnFremstiltKravFor to LocalDate.of(2024, 1, 1), barnUtenKrav to LocalDate.of(2025, 1, 1))
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, fødselsdatoer)
                }

            // Assert
            val forventetBeskrivelse = "Vilkår «Bor med søker» for barna født 01.01.2024 og 01.01.2025 er ikke oppfylt.\nSøknaden må behandles manuelt."
            assertThat(feil.message).isEqualTo(forventetBeskrivelse)
            assertThat(feil.årsaker).containsExactly(BARN_VILKÅR_BOR_MED_SØKER, BARN_VILKÅR_BOR_MED_SØKER)
        }

        @Test
        fun `skal gi en søkerårsak og to like barnårsaker men bare én for flere perioder hos samme barn`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = { vurdering ->
                        setOf(søker, barnFremstiltKravFor, barnUtenKrav)
                            .map { aktør ->
                                lagPersonResultat(
                                    vilkårsvurdering = vurdering,
                                    aktør = aktør,
                                    lagVilkårResultater = { personResultat ->
                                        val feiletVilkår =
                                            lagVilkårResultat(
                                                personResultat = personResultat,
                                                vilkårType = Vilkår.BOSATT_I_RIKET,
                                                resultat = Resultat.IKKE_OPPFYLT,
                                            )
                                        val resultater =
                                            if (aktør == barnFremstiltKravFor) {
                                                setOf(feiletVilkår, feiletVilkår.copy(periodeFom = LocalDate.of(2025, 1, 1)))
                                            } else {
                                                setOf(feiletVilkår)
                                            }
                                        if (aktør == søker) resultater else resultater + lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT)
                                    },
                                )
                            }.toSet()
                    },
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(
                        vilkårsvurdering,
                        mapOf(barnFremstiltKravFor to LocalDate.of(2024, 1, 1), barnUtenKrav to LocalDate.of(2025, 1, 1)),
                    )
                }

            // Assert
            assertThat(feil.årsaker).containsExactlyInAnyOrder(
                SØKER_VILKÅR_BOSATT_I_RIKET,
                BARN_VILKÅR_BOSATT_I_RIKET,
                BARN_VILKÅR_BOSATT_I_RIKET,
            )
        }

        @Test
        fun `skal feile uten å klassifisere barn uten under 18 år som barn når bor med søker feiler`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = { vurdering ->
                        setOf(
                            lagPersonResultat(
                                vilkårsvurdering = vurdering,
                                aktør = barnFremstiltKravFor,
                                lagVilkårResultater = { personResultat ->
                                    setOf(lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.BOR_MED_SØKER, resultat = Resultat.IKKE_OPPFYLT))
                                },
                            ),
                        )
                    },
                )

            // Act & Assert
            val feil = assertThrows<Feil> { AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, emptyMap()) }
            assertThat(feil.message).contains("BOR_MED_SØKER").doesNotContain(barnFremstiltKravFor.aktørId)
        }

        @Test
        fun `skal gi generell feil når fødselsdato mangler for barn med feilet bor vilkår`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurderingMedIkkeOppfyltBorMedSøkerVilkår(listOf(barnFremstiltKravFor))

            // Act & Assert
            val feil = assertThrows<Feil> { AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, emptyMap()) }
            assertThat(feil.message).isEqualTo("Fant ikke fødselsdato for barn for vilkår BOR_MED_SØKER.")
            assertThat(feil.toString()).doesNotContain(barnFremstiltKravFor.aktørId)
        }

        @Test
        fun `skal skrive at vilkåret ikke kunne vurderes når det ikke er vurdert`() {
            // Arrange
            val vilkårsvurdering = lagVilkårsvurderingMedFeiledeVilkår(Triple(søker, Vilkår.LOVLIG_OPPHOLD, Resultat.IKKE_VURDERT))

            // Act
            val feil = assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, emptyMap()) }

            // Assert
            assertThat(feil.message).isEqualTo("Vilkår «Lovlig opphold» for søker kunne ikke vurderes automatisk og er ikke preutfylt.\nSøknaden må behandles manuelt.")
        }

        @Test
        fun `skal samle søker og barn sortert etter fødselsdato i samme setning`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingMedFeiledeVilkår(
                    Triple(barnUtenKrav, Vilkår.BOSATT_I_RIKET, Resultat.IKKE_OPPFYLT),
                    Triple(søker, Vilkår.BOSATT_I_RIKET, Resultat.IKKE_OPPFYLT),
                    Triple(barnFremstiltKravFor, Vilkår.BOSATT_I_RIKET, Resultat.IKKE_OPPFYLT),
                )
            val fødselsdatoer = mapOf(barnUtenKrav to LocalDate.of(2026, 2, 2), barnFremstiltKravFor to LocalDate.of(2024, 1, 1))

            // Act
            val feil = assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, fødselsdatoer) }

            // Assert
            assertThat(feil.message).isEqualTo("Vilkår «Bosatt i riket» for søker og for barna født 01.01.2024 og 02.02.2026 er ikke oppfylt.\nSøknaden må behandles manuelt.")
        }

        @Test
        fun `skal skrive én setning per vilkår med søker først`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingMedFeiledeVilkår(
                    Triple(barnFremstiltKravFor, Vilkår.BOR_MED_SØKER, Resultat.IKKE_OPPFYLT),
                    Triple(søker, Vilkår.LOVLIG_OPPHOLD, Resultat.IKKE_OPPFYLT),
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, mapOf(barnFremstiltKravFor to LocalDate.of(2026, 2, 2)))
                }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Vilkår «Lovlig opphold» for søker er ikke oppfylt.\n" +
                    "Vilkår «Bor med søker» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                    "Søknaden må behandles manuelt.",
            )
        }

        @Test
        fun `skal skrive ikke oppfylt før kunne ikke vurderes`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingMedFeiledeVilkår(
                    Triple(søker, Vilkår.LOVLIG_OPPHOLD, Resultat.IKKE_VURDERT),
                    Triple(barnFremstiltKravFor, Vilkår.BOR_MED_SØKER, Resultat.IKKE_OPPFYLT),
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, mapOf(barnFremstiltKravFor to LocalDate.of(2026, 2, 2)))
                }

            // Assert
            val forventetBeskrivelse =
                "Vilkår «Bor med søker» for barnet født 02.02.2026 er ikke oppfylt.\n" +
                    "Vilkår «Lovlig opphold» for søker kunne ikke vurderes automatisk og er ikke preutfylt.\n" +
                    "Søknaden må behandles manuelt."
            assertThat(feil.message).isEqualTo(forventetBeskrivelse)
        }

        @ParameterizedTest
        @CsvSource(
            delimiter = '|',
            value = [
                "2024-01-01|barnet født 01.01.2024",
                "2024-01-01,2024-01-01|begge barna født 01.01.2024",
                "2024-01-01,2024-01-01,2024-01-01|de tre barna født 01.01.2024",
                "2026-02-02,2019-05-10|barna født 10.05.2019 og 02.02.2026",
                "2026-02-02,2019-05-10,2022-06-15|barna født 10.05.2019, 15.06.2022 og 02.02.2026",
            ],
        )
        fun `skal beskrive barna med fødselsdato`(
            datoer: String,
            forventetHvem: String,
        ) {
            // Arrange
            val fødselsdatoerPerAktør = datoer.split(",").associate { lagPerson(type = PersonType.BARN).aktør to LocalDate.parse(it) }
            val vilkårsvurdering = lagVilkårsvurderingMedIkkeOppfyltBorMedSøkerVilkår(fødselsdatoerPerAktør.keys)

            // Act
            val feil = assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtVilkårsvurderingErOppfylt(vilkårsvurdering, fødselsdatoerPerAktør) }

            // Assert
            assertThat(feil.message).isEqualTo("Vilkår «Bor med søker» for $forventetHvem er ikke oppfylt.\nSøknaden må behandles manuelt.")
        }

        private fun lagVilkårsvurderingMedFeiledeVilkår(vararg feiledeVilkår: Triple<Aktør, Vilkår, Resultat>) =
            lagVilkårsvurdering(
                behandling = behandling,
                lagPersonResultater = { vurdering ->
                    feiledeVilkår
                        .groupBy({ it.first }, { it.second to it.third })
                        .map { (aktør, vilkårOgResultater) ->
                            lagPersonResultat(
                                vilkårsvurdering = vurdering,
                                aktør = aktør,
                                lagVilkårResultater = { personResultat ->
                                    val feiledeVilkårResultater =
                                        vilkårOgResultater.map { (vilkår, resultat) ->
                                            lagVilkårResultat(
                                                personResultat = personResultat,
                                                vilkårType = vilkår,
                                                resultat = resultat,
                                            )
                                        }
                                    if (aktør == søker) {
                                        feiledeVilkårResultater.toSet()
                                    } else {
                                        (feiledeVilkårResultater + lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT)).toSet()
                                    }
                                },
                            )
                        }.toSet()
                },
            )

        private fun lagVilkårsvurderingMedIkkeOppfyltBorMedSøkerVilkår(aktører: Collection<Aktør>) =
            lagVilkårsvurdering(
                behandling = behandling,
                lagPersonResultater = { vurdering ->
                    aktører
                        .map { aktør ->
                            lagPersonResultat(vilkårsvurdering = vurdering, aktør = aktør, lagVilkårResultater = { personResultat ->
                                setOf(
                                    lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.UNDER_18_ÅR, resultat = Resultat.OPPFYLT),
                                    lagVilkårResultat(personResultat = personResultat, vilkårType = Vilkår.BOR_MED_SØKER, resultat = Resultat.IKKE_OPPFYLT),
                                )
                            })
                        }.toSet()
                },
            )
    }

    @Nested
    inner class ValiderAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll {
        private fun lagVilkårsvurderingMedVilkår(
            aktør: Aktør,
            vilkårMedBegrunnelse: Map<Vilkår, BegrunnelseForManuellKontrollAvVilkår?>,
        ) = lagVilkårsvurdering(
            behandling = behandling,
            lagPersonResultater = { vurdering ->
                setOf(
                    lagPersonResultat(
                        vilkårsvurdering = vurdering,
                        aktør = aktør,
                        lagVilkårResultater = { personResultat ->
                            vilkårMedBegrunnelse
                                .map { (vilkår, begrunnelseForManuellKontroll) ->
                                    lagVilkårResultat(
                                        personResultat = personResultat,
                                        vilkårType = vilkår,
                                    ).copy(begrunnelseForManuellKontroll = begrunnelseForManuellKontroll)
                                }.toSet()
                        },
                    ),
                )
            },
        )

        @Test
        fun `skal ikke kaste feil når ingen vilkår har begrunnelse for manuell kontroll`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingMedVilkår(
                    aktør = søker,
                    vilkårMedBegrunnelse = mapOf(Vilkår.LOVLIG_OPPHOLD to null, Vilkår.BOSATT_I_RIKET to null),
                )

            // Act & Assert
            assertDoesNotThrow { AutovedtakSøknadValidering.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(vilkårsvurdering) }
        }

        @ParameterizedTest
        @EnumSource(value = BegrunnelseForManuellKontrollAvVilkår::class)
        fun `skal kaste feil for alle typer begrunnelse for manuell kontroll`(begrunnelseForManuellKontroll: BegrunnelseForManuellKontrollAvVilkår) {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingMedVilkår(
                    aktør = søker,
                    vilkårMedBegrunnelse = mapOf(Vilkår.LOVLIG_OPPHOLD to begrunnelseForManuellKontroll),
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(vilkårsvurdering)
                }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Vilkår «Lovlig opphold» må kontrolleres.\nSøknaden må behandles manuelt.",
            )
            assertThat(feil.årsaker).containsExactly(AutovedtakSøknadMåBehandlesManueltÅrsak.VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL)
        }

        @ParameterizedTest
        @EnumSource(value = PersonType::class, names = ["SØKER", "BARN"])
        fun `skal kaste feil når søker eller barn har vilkår med begrunnelse for manuell kontroll`(personType: PersonType) {
            // Arrange
            val aktør = if (personType == PersonType.SØKER) søker else barnFremstiltKravFor

            val vilkårsvurdering =
                lagVilkårsvurderingMedVilkår(
                    aktør = aktør,
                    vilkårMedBegrunnelse = mapOf(Vilkår.LOVLIG_OPPHOLD to BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_ARBEIDSFORHOLD),
                )

            // Act & Assert
            assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                AutovedtakSøknadValidering.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(vilkårsvurdering)
            }
        }

        @Test
        fun `skal vise hvert vilkår med begrunnelse for manuell kontroll én gang og sortert i beskrivelsen`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurdering(
                    behandling = behandling,
                    lagPersonResultater = { vurdering ->
                        setOf(søker, barnFremstiltKravFor)
                            .map { aktør ->
                                lagPersonResultat(vilkårsvurdering = vurdering, aktør = aktør, lagVilkårResultater = { personResultat ->
                                    setOf(
                                        lagVilkårResultat(
                                            personResultat = personResultat,
                                            vilkårType = Vilkår.LOVLIG_OPPHOLD,
                                        ).copy(
                                            begrunnelseForManuellKontroll = BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_ARBEIDSFORHOLD,
                                        ),
                                        lagVilkårResultat(
                                            personResultat = personResultat,
                                            vilkårType = Vilkår.BOSATT_I_RIKET,
                                        ).copy(
                                            begrunnelseForManuellKontroll = BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_FRA_SØKNAD,
                                        ),
                                        lagVilkårResultat(
                                            personResultat = personResultat,
                                            vilkårType = Vilkår.UNDER_18_ÅR,
                                        ),
                                    )
                                })
                            }.toSet()
                    },
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(vilkårsvurdering)
                }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Vilkår «Bosatt i riket» og «Lovlig opphold» må kontrolleres.\nSøknaden må behandles manuelt.",
            )
            assertThat(feil.årsaker).containsExactly(AutovedtakSøknadMåBehandlesManueltÅrsak.VILKÅRSVURDERING_INNEHOLDER_BEGRUNNELSE_FOR_MANUELL_KONTROLL)
        }

        @Test
        fun `skal skille vilkårene med komma og og når mer enn to vilkår må kontrolleres`() {
            // Arrange
            val vilkårsvurdering =
                lagVilkårsvurderingMedVilkår(
                    aktør = søker,
                    vilkårMedBegrunnelse =
                        mapOf(
                            Vilkår.UTVIDET_BARNETRYGD to BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_FRA_SØKNAD,
                            Vilkår.LOVLIG_OPPHOLD to BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_OM_ARBEIDSFORHOLD,
                            Vilkår.BOSATT_I_RIKET to BegrunnelseForManuellKontrollAvVilkår.INFORMASJON_FRA_SØKNAD,
                        ),
                )

            // Act
            val feil =
                assertThrows<AutovedtakSøknadMåBehandlesManueltFeil> {
                    AutovedtakSøknadValidering.validerAtVilkårsvurderingenIkkeHarBegrunnelseForManuellKontroll(vilkårsvurdering)
                }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Vilkår «Bosatt i riket», «Lovlig opphold» og «Utvidet barnetrygd» må kontrolleres.\nSøknaden må behandles manuelt.",
            )
        }
    }

    @Nested
    inner class ValiderAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger {
        private val tidligereBarn = lagPerson(type = PersonType.BARN).aktør

        private fun lagAndel(
            aktør: Aktør,
            fom: YearMonth,
            tom: YearMonth,
            behandling: Behandling = this@AutovedtakSøknadValideringTest.behandling,
            beløp: Int = 1968,
            ytelseType: YtelseType = YtelseType.ORDINÆR_BARNETRYGD,
            prosent: BigDecimal = BigDecimal(100),
        ) = lagAndelTilkjentYtelse(fom = fom, tom = tom, aktør = aktør, behandling = behandling, beløp = beløp, ytelseType = ytelseType, prosent = prosent)

        private fun valider(
            andelerDenneBehandlingen: List<AndelTilkjentYtelse>,
            andelerForrigeBehandling: List<AndelTilkjentYtelse> = emptyList(),
            infotrygdstønaderTilSøker: List<Stønad> = emptyList(),
        ) = AutovedtakSøknadValidering.validerAtInnvilgedePerioderIkkeOverlapperMedTidligereUtbetalinger(
            andelerDenneBehandlingen = andelerDenneBehandlingen,
            andelerForrigeBehandling = andelerForrigeBehandling,
            infotrygdstønaderTilSøker = infotrygdstønaderTilSøker,
        )

        @Test
        fun `skal ikke kaste feil når søker ikke har hatt tidligere utbetalinger`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen) }
        }

        @Test
        fun `skal ikke kaste feil når innvilget periode starter etter at tidligere utbetaling er avsluttet`() {
            // Arrange
            val tidligereAndel = lagAndel(tidligereBarn, YearMonth.of(2020, 1), YearMonth.of(2024, 12), behandling = forrigeBehandling)
            val andelerDenneBehandlingen =
                listOf(
                    lagAndel(tidligereBarn, YearMonth.of(2020, 1), YearMonth.of(2024, 12)),
                    lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)),
                )

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen = andelerDenneBehandlingen, andelerForrigeBehandling = listOf(tidligereAndel)) }
        }

        @Test
        fun `skal kaste feil når innvilget periode overlapper med tidligere periode satt til 0 prosent pga endret utbetaling`() {
            // Arrange
            val tidligereAndel = lagAndel(tidligereBarn, YearMonth.of(2025, 1), YearMonth.of(2030, 12), behandling = forrigeBehandling, beløp = 0, prosent = BigDecimal.ZERO)
            val andelerDenneBehandlingen =
                listOf(
                    lagAndel(tidligereBarn, YearMonth.of(2025, 1), YearMonth.of(2030, 12), beløp = 0, prosent = BigDecimal.ZERO),
                    lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)),
                )

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> {
                valider(andelerDenneBehandlingen = andelerDenneBehandlingen, andelerForrigeBehandling = listOf(tidligereAndel))
            }
        }

        @Test
        fun `skal kaste feil når innvilget periode for et annet barn overlapper med tidligere utbetaling`() {
            // Arrange
            val tidligereAndel = lagAndel(tidligereBarn, YearMonth.of(2020, 1), YearMonth.of(2025, 3), behandling = forrigeBehandling)
            val andelerDenneBehandlingen =
                listOf(
                    lagAndel(tidligereBarn, YearMonth.of(2020, 1), YearMonth.of(2025, 3)),
                    lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)),
                )

            // Act
            val feil =
                assertThrows<AutovedtakMåBehandlesManueltFeil> {
                    valider(andelerDenneBehandlingen = andelerDenneBehandlingen, andelerForrigeBehandling = listOf(tidligereAndel))
                }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.",
            )
        }

        @Test
        fun `skal kaste feil når innvilget periode overlapper med tidligere utbetaling av utvidet barnetrygd til søker`() {
            // Arrange
            val tidligereAndel = lagAndel(søker, YearMonth.of(2024, 1), YearMonth.of(2025, 6), behandling = forrigeBehandling, ytelseType = YtelseType.UTVIDET_BARNETRYGD)
            val andelerDenneBehandlingen =
                listOf(
                    lagAndel(søker, YearMonth.of(2024, 1), YearMonth.of(2025, 6), ytelseType = YtelseType.UTVIDET_BARNETRYGD),
                    lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 6), YearMonth.of(2030, 12)),
                )

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> {
                valider(andelerDenneBehandlingen = andelerDenneBehandlingen, andelerForrigeBehandling = listOf(tidligereAndel))
            }
        }

        @Test
        fun `skal kaste feil når tidligere utbetalt andel endres i denne behandlingen`() {
            // Arrange
            val tidligereAndel = lagAndel(tidligereBarn, YearMonth.of(2025, 1), YearMonth.of(2030, 12), behandling = forrigeBehandling, beløp = 1000)
            val andelerDenneBehandlingen = listOf(lagAndel(tidligereBarn, YearMonth.of(2025, 1), YearMonth.of(2030, 12), beløp = 1968))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> {
                valider(andelerDenneBehandlingen = andelerDenneBehandlingen, andelerForrigeBehandling = listOf(tidligereAndel))
            }
        }

        @Test
        fun `skal ikke kaste feil når stønad i Infotrygd er opphørt før innvilget periode`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)))
            val infotrygdstønad = lagInfotrygdstønad(virkningFom = YearMonth.of(2020, 1), opphørtFom = YearMonth.of(2025, 1))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen = andelerDenneBehandlingen, infotrygdstønaderTilSøker = listOf(infotrygdstønad)) }
        }

        @Test
        fun `skal ikke kaste feil når stønad i Infotrygd er feilregistrert`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)))
            val infotrygdstønad = lagInfotrygdstønad(virkningFom = YearMonth.of(2025, 3), opphørtFom = YearMonth.of(2025, 3))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen = andelerDenneBehandlingen, infotrygdstønaderTilSøker = listOf(infotrygdstønad)) }
        }

        @Test
        fun `skal kaste feil når innvilget periode overlapper med opphørt stønad i Infotrygd`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)))
            val infotrygdstønad = lagInfotrygdstønad(virkningFom = YearMonth.of(2020, 1), opphørtFom = YearMonth.of(2025, 2))

            // Act
            val feil =
                assertThrows<AutovedtakMåBehandlesManueltFeil> {
                    valider(andelerDenneBehandlingen = andelerDenneBehandlingen, infotrygdstønaderTilSøker = listOf(infotrygdstønad))
                }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.",
            )
        }

        @Test
        fun `skal kaste feil når innvilget periode overlapper med løpende stønad i Infotrygd`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor, YearMonth.of(2025, 1), YearMonth.of(2030, 12)))
            val infotrygdstønad = lagInfotrygdstønad(virkningFom = YearMonth.of(2020, 1), opphørtFom = null)

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> {
                valider(andelerDenneBehandlingen = andelerDenneBehandlingen, infotrygdstønaderTilSøker = listOf(infotrygdstønad))
            }
        }
    }

    @Nested
    inner class ValiderAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget {
        @ParameterizedTest
        @EnumSource(value = Behandlingsresultat::class, names = ["INNVILGET", "DELVIS_INNVILGET"])
        fun `skal ikke kaste feil når behandlingsresultatet er gyldig`(behandlingsresultat: Behandlingsresultat) {
            // Act & Assert
            assertDoesNotThrow { AutovedtakSøknadValidering.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(behandlingsresultat) }
        }

        @ParameterizedTest
        @EnumSource(value = Behandlingsresultat::class, names = ["INNVILGET", "DELVIS_INNVILGET"], mode = EnumSource.Mode.EXCLUDE)
        fun `skal kaste feil når behandlingsresultatet er ugyldig`(behandlingsresultat: Behandlingsresultat) {
            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtBehandlingsresultatErInnvilgetEllerDelvisInnvilget(behandlingsresultat) }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.",
            )
        }
    }

    @Nested
    inner class ValiderAtKunPersonerFremstiltKravForHarEndringIAndeler {
        private fun lagAndel(
            aktør: Aktør,
            behandling: Behandling = this@AutovedtakSøknadValideringTest.behandling,
            beløp: Int = 1054,
            prosent: BigDecimal = BigDecimal(100),
            ytelseType: YtelseType = YtelseType.ORDINÆR_BARNETRYGD,
            fom: YearMonth = YearMonth.of(2025, 1),
            tom: YearMonth = YearMonth.of(2030, 12),
        ) = lagAndelTilkjentYtelse(
            fom = fom,
            tom = tom,
            aktør = aktør,
            behandling = behandling,
            beløp = beløp,
            prosent = prosent,
            ytelseType = ytelseType,
        )

        private fun valider(
            andelerDenneBehandlingen: List<AndelTilkjentYtelse>,
            andelerForrigeBehandling: List<AndelTilkjentYtelse> = emptyList(),
            personerFremstiltKravFor: Set<Aktør> = setOf(barnFremstiltKravFor),
        ) = AutovedtakSøknadValidering.validerAtKunPersonerFremstiltKravForHarEndringIAndeler(
            behandlingId = behandling.id,
            andelerDenneBehandlingen = andelerDenneBehandlingen,
            andelerForrigeBehandling = andelerForrigeBehandling,
            personerFremstiltKravFor = personerFremstiltKravFor,
        )

        @Test
        fun `skal ikke kaste feil når bare barn med krav får nye andeler`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen) }
        }

        @Test
        fun `skal kaste feil når barn uten krav får ny andel`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav))

            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen) }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.",
            )
        }

        @Test
        fun `skal telle alle personer uten krav i feilmeldingen`() {
            // Arrange
            val annetBarnUtenKrav = lagPerson(type = PersonType.BARN).aktør
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav), lagAndel(annetBarnUtenKrav))

            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen) }

            // Assert
            assertThat(feil.message).isEqualTo(
                "Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.",
            )
        }

        @Test
        fun `skal kaste feil når barn uten krav får ny andel med 0 i beløp`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav, beløp = 0))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen) }
        }

        @Test
        fun `skal kaste feil når barn uten krav mister andel`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor))
            val andelerForrigeBehandling = listOf(lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal ikke kaste feil når andelene til barn uten krav er uendret`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav))
            val andelerForrigeBehandling = listOf(lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal kaste feil når andelen til barn uten krav forkortes`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav, tom = YearMonth.of(2027, 12)))
            val andelerForrigeBehandling = listOf(lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal kaste feil når andelen til barn uten krav starter tidligere`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav, fom = YearMonth.of(2024, 1)))
            val andelerForrigeBehandling = listOf(lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal ikke kaste feil når bare barn med krav har endret periode`() {
            // Arrange
            val andelerDenneBehandlingen =
                listOf(lagAndel(barnFremstiltKravFor, tom = YearMonth.of(2032, 12)), lagAndel(barnUtenKrav))
            val andelerForrigeBehandling =
                listOf(lagAndel(barnFremstiltKravFor, behandling = forrigeBehandling), lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal ikke kaste feil når bare barn med krav har endret beløp`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor, beløp = 2000), lagAndel(barnUtenKrav))
            val andelerForrigeBehandling =
                listOf(lagAndel(barnFremstiltKravFor, behandling = forrigeBehandling), lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal ikke kaste feil når prosent bare har ulik skala`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(barnUtenKrav, prosent = BigDecimal("100.00")))
            val andelerForrigeBehandling = listOf(lagAndel(barnUtenKrav, behandling = forrigeBehandling, prosent = BigDecimal(100)))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @ParameterizedTest
        @EnumSource(EndretFelt::class)
        fun `skal kaste feil når ett felt er endret for barn uten krav`(endretFelt: EndretFelt) {
            // Arrange
            val forrigeAndel = lagAndel(barnUtenKrav, behandling = forrigeBehandling)
            val nyAndel =
                when (endretFelt) {
                    EndretFelt.SATS -> forrigeAndel.copy(sats = 2000)
                    EndretFelt.PROSENT -> forrigeAndel.copy(prosent = BigDecimal(50))
                    EndretFelt.KALKULERT_UTBETALINGSBELØP -> forrigeAndel.copy(kalkulertUtbetalingsbeløp = 2000)
                    EndretFelt.NASJONALT_PERIODEBELØP -> forrigeAndel.copy(nasjonaltPeriodebeløp = 2000)
                    EndretFelt.DIFFERANSEBEREGNET_PERIODEBELØP -> forrigeAndel.copy(differanseberegnetPeriodebeløp = 500)
                    EndretFelt.BELØP_UTEN_ENDRET_UTBETALING -> forrigeAndel.copy(beløpUtenEndretUtbetaling = 2000)
                }

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(listOf(nyAndel), listOf(forrigeAndel)) }
        }

        @Test
        fun `skal kaste feil når barn uten krav får ny ytelsetype`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnUtenKrav), lagAndel(barnUtenKrav, ytelseType = YtelseType.FINNMARKSTILLEGG))
            val andelerForrigeBehandling = listOf(lagAndel(barnUtenKrav, behandling = forrigeBehandling))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen, andelerForrigeBehandling) }
        }

        @Test
        fun `skal kaste feil når søker får utvidet uten krav`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(søker, ytelseType = YtelseType.UTVIDET_BARNETRYGD))

            // Act & Assert
            assertThrows<AutovedtakMåBehandlesManueltFeil> { valider(andelerDenneBehandlingen) }
        }

        @Test
        fun `skal ikke kaste feil når søker får utvidet med krav`() {
            // Arrange
            val andelerDenneBehandlingen = listOf(lagAndel(barnFremstiltKravFor), lagAndel(søker, ytelseType = YtelseType.UTVIDET_BARNETRYGD))

            // Act & Assert
            assertDoesNotThrow { valider(andelerDenneBehandlingen, personerFremstiltKravFor = setOf(barnFremstiltKravFor, søker)) }
        }
    }

    @Nested
    inner class ValiderAtSimuleringGirUtbetaling {
        @Test
        fun `skal ikke kaste feil når simuleringen gir utbetaling`() {
            // Arrange
            val simulering = listOf(lagØkonomiSimuleringMottaker(behandling = behandling, økonomiSimuleringPostering = listOf(lagØkonomiSimuleringPostering(beløp = 100))))

            // Act & Assert
            assertDoesNotThrow { AutovedtakSøknadValidering.validerAtSimuleringGirUtbetaling(simulering) }
        }

        @Test
        fun `skal kaste feil når simuleringen ikke gir utbetaling`() {
            // Arrange
            val simulering = listOf(lagØkonomiSimuleringMottaker(behandling = behandling, økonomiSimuleringPostering = listOf(lagØkonomiSimuleringPostering(beløp = 0))))

            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtSimuleringGirUtbetaling(simulering) }

            // Assert
            assertThat(feil.message).isEqualTo("Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.")
        }

        @Test
        fun `skal kaste feil når simuleringen er tom`() {
            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtSimuleringGirUtbetaling(emptyList()) }

            // Assert
            assertThat(feil.message).isEqualTo("Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.")
        }

        @Test
        fun `skal kaste feil når simuleringen ikke gir utbetaling og beløpet har desimaler`() {
            // Arrange
            val postering = lagØkonomiSimuleringPostering(beløp = 0).copy(beløp = BigDecimal("0.00"))
            val simulering = listOf(lagØkonomiSimuleringMottaker(behandling = behandling, økonomiSimuleringPostering = listOf(postering)))

            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtSimuleringGirUtbetaling(simulering) }

            // Assert
            assertThat(feil.message).isEqualTo("Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.")
        }
    }

    @Nested
    inner class ValiderAtDetIkkeErFeilutbetaling {
        @Test
        fun `skal ikke kaste feil når det ikke er feilutbetaling`() {
            // Arrange
            val simulering = listOf(lagØkonomiSimuleringMottaker(behandling = behandling, økonomiSimuleringPostering = listOf(lagØkonomiSimuleringPostering(beløp = 100))))

            // Act & Assert
            assertDoesNotThrow { AutovedtakSøknadValidering.validerAtDetIkkeErFeilutbetaling(simulering) }
        }

        @Test
        fun `skal kaste feil når det er feilutbetaling`() {
            // Arrange
            val feilutbetaling = lagØkonomiSimuleringPostering(beløp = 100, posteringType = PosteringType.FEILUTBETALING)
            val simulering = listOf(lagØkonomiSimuleringMottaker(behandling = behandling, økonomiSimuleringPostering = listOf(feilutbetaling)))

            // Act
            val feil = assertThrows<AutovedtakMåBehandlesManueltFeil> { AutovedtakSøknadValidering.validerAtDetIkkeErFeilutbetaling(simulering) }

            // Assert
            assertThat(feil.message).isEqualTo("Systemet klarte ikke å gjennomføre automatisk behandling av søknaden.\nSøknaden må behandles manuelt.")
        }
    }

    enum class EndretFelt {
        SATS,
        PROSENT,
        KALKULERT_UTBETALINGSBELØP,
        NASJONALT_PERIODEBELØP,
        DIFFERANSEBEREGNET_PERIODEBELØP,
        BELØP_UTEN_ENDRET_UTBETALING,
    }
}
