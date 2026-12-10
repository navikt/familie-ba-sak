package no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse

import no.nav.familie.ba.sak.common.Feil
import no.nav.familie.ba.sak.datagenerator.lagPersonResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårResultat
import no.nav.familie.ba.sak.datagenerator.lagVilkårsvurdering
import no.nav.familie.ba.sak.datagenerator.randomAktør
import no.nav.familie.ba.sak.kjerne.autovedtak.fødselshendelse.Resultat
import no.nav.familie.ba.sak.kjerne.autovedtak.søknad.beskrivelse.Vilkårbeskrivelsegrunnlag.Utfall
import no.nav.familie.ba.sak.kjerne.vilkårsvurdering.domene.Vilkår
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

class VilkårbeskrivelsegrunnlagTest {
    private val vilkårsvurdering = lagVilkårsvurdering()

    @Nested
    inner class UtfallOpprett {
        @Test
        fun `skal gi ikke oppfylt når vilkåret ikke er oppfylt`() {
            // Arrange
            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOSATT_I_RIKET,
                                resultat = Resultat.IKKE_OPPFYLT,
                            ),
                        )
                    },
                )

            // Act
            val utfall = Utfall.opprett(personResultat, Vilkår.BOSATT_I_RIKET)

            // Assert
            assertThat(utfall).isEqualTo(Utfall.IKKE_OPPFYLT)
        }

        @Test
        fun `skal gi kunne ikke vurderes når vilkåret ikke er vurdert`() {
            // Arrange
            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOSATT_I_RIKET,
                                resultat = Resultat.IKKE_VURDERT,
                            ),
                        )
                    },
                )

            // Act
            val utfall = Utfall.opprett(personResultat, Vilkår.BOSATT_I_RIKET)

            // Assert
            assertThat(utfall).isEqualTo(Utfall.KUNNE_IKKE_VURDERES)
        }

        @Test
        fun `skal gi ikke oppfylt når én av flere perioder for vilkåret ikke er oppfylt`() {
            // Arrange
            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOSATT_I_RIKET,
                                resultat = Resultat.IKKE_VURDERT,
                                periodeFom = LocalDate.of(2024, 1, 1),
                                periodeTom = LocalDate.of(2024, 12, 31),
                            ),
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOSATT_I_RIKET,
                                resultat = Resultat.IKKE_OPPFYLT,
                                periodeFom = LocalDate.of(2025, 1, 1),
                                periodeTom = null,
                            ),
                        )
                    },
                )

            // Act
            val utfall = Utfall.opprett(personResultat, Vilkår.BOSATT_I_RIKET)

            // Assert
            assertThat(utfall).isEqualTo(Utfall.IKKE_OPPFYLT)
        }

        @Test
        fun `skal bare se på det aktuelle vilkåret`() {
            // Arrange
            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOSATT_I_RIKET,
                                resultat = Resultat.IKKE_OPPFYLT,
                            ),
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.LOVLIG_OPPHOLD,
                                resultat = Resultat.IKKE_VURDERT,
                            ),
                        )
                    },
                )

            // Act
            val utfall = Utfall.opprett(personResultat, Vilkår.LOVLIG_OPPHOLD)

            // Assert
            assertThat(utfall).isEqualTo(Utfall.KUNNE_IKKE_VURDERES)
        }
    }

    @Nested
    inner class SøkerOpprett {
        @Test
        fun `skal opprette grunnlag for søker med vilkår og utfall`() {
            // Arrange
            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.LOVLIG_OPPHOLD,
                                resultat = Resultat.IKKE_OPPFYLT,
                            ),
                        )
                    },
                )

            val vilkårSomKreverManuellBehandling = personResultat to personResultat.vilkårResultater.single()

            // Act
            val vilkårbeskrivelsegrunnlag = Vilkårbeskrivelsegrunnlag.Søker.opprett(vilkårSomKreverManuellBehandling)

            // Assert
            assertThat(vilkårbeskrivelsegrunnlag).isEqualTo(Vilkårbeskrivelsegrunnlag.Søker(Vilkår.LOVLIG_OPPHOLD, Utfall.IKKE_OPPFYLT))
        }
    }

    @Nested
    inner class BarnOpprett {
        @Test
        fun `skal opprette grunnlag for barn med vilkår, utfall og fødselsdato`() {
            // Arrange
            val aktør = randomAktør()

            val fødselsdato = LocalDate.of(2024, 1, 1)

            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    aktør = aktør,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOR_MED_SØKER,
                                resultat = Resultat.IKKE_VURDERT,
                            ),
                        )
                    },
                )

            val vilkårSomKreverManuellBehandling = personResultat to personResultat.vilkårResultater.single()

            // Act
            val vilkårbeskrivelsegrunnlag = Vilkårbeskrivelsegrunnlag.Barn.opprett(vilkårSomKreverManuellBehandling, mapOf(aktør to fødselsdato))

            // Assert
            assertThat(vilkårbeskrivelsegrunnlag).isEqualTo(Vilkårbeskrivelsegrunnlag.Barn(Vilkår.BOR_MED_SØKER, Utfall.KUNNE_IKKE_VURDERES, fødselsdato))
        }

        @Test
        fun `skal kaste feil når fødselsdato for barnet mangler`() {
            // Arrange
            val personResultat =
                lagPersonResultat(
                    vilkårsvurdering = vilkårsvurdering,
                    lagVilkårResultater = { personResultat ->
                        setOf(
                            lagVilkårResultat(
                                personResultat = personResultat,
                                vilkårType = Vilkår.BOR_MED_SØKER,
                                resultat = Resultat.IKKE_OPPFYLT,
                            ),
                        )
                    },
                )

            val vilkårSomKreverManuellBehandling = personResultat to personResultat.vilkårResultater.single()

            // Act & Assert
            val feil =
                assertThrows<Feil> {
                    Vilkårbeskrivelsegrunnlag.Barn.opprett(vilkårSomKreverManuellBehandling, emptyMap())
                }
            assertThat(feil.message).isEqualTo("Fant ikke fødselsdato for barn for vilkår BOR_MED_SØKER.")
        }
    }
}
