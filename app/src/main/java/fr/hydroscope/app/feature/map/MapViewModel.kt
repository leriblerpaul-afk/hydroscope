package fr.hydroscope.app.feature.map

import fr.hydroscope.core.model.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.hydroscope.app.AppContainer
import fr.hydroscope.app.env.OndeObs
import fr.hydroscope.app.env.TempStation
import fr.hydroscope.app.feature.env.OndeColors
import fr.hydroscope.app.feature.env.OndeLegend
import fr.hydroscope.app.feature.env.TEMP_COLOR
import fr.hydroscope.app.feature.env.QUALITY_COLOR
import fr.hydroscope.app.feature.env.BIO_COLOR
import fr.hydroscope.app.feature.env.FISH_COLOR
import fr.hydroscope.app.piezo.Piezometer
import fr.hydroscope.core.common.FrenchDates
import fr.hydroscope.app.ui.LocalAppContainer
import fr.hydroscope.app.util.shortCause
import fr.hydroscope.core.common.FrenchFormat
import fr.hydroscope.core.data.StationPin
import fr.hydroscope.core.designsystem.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.pow

data class MapUiState(
    val pins: List<StationPin> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** Piézomètres actifs géolocalisés (chargés à la première demande de la couche « Nappes »). */
    val piezos: List<Piezometer> = emptyList(),
    val piezoLoading: Boolean = false,
    val piezoError: String? = null,
    val piezoProgress: String? = null,
    /** Dernière observation ONDE de chaque station (400 derniers jours). */
    val onde: List<OndeObs> = emptyList(),
    val ondeLoading: Boolean = false,
    val ondeError: String? = null,
    /** Stations de mesure de la température de l'eau. */
    val temps: List<TempStation> = emptyList(),
    /** Dernier jour sondé avec mesure publiée, par station (null : activité inconnue). */
    val tempLast: Map<String, String>? = null,
    val tempTotal: Int = 0,
    val tempLoading: Boolean = false,
    val tempProgress: String? = null,
    val tempError: String? = null,
    /** Tronçons Vigicrues avec tracé et vigilance officielle (chargés à la première demande). */
    val vigilance: List<fr.hydroscope.data.vigicrues.VigilanceShape> = emptyList(),
    val vigilanceAt: java.time.Instant? = null,
    val vigilanceLoading: Boolean = false,
    val vigilanceError: String? = null,
    /** Stations « qualité de l'eau » prélevées depuis un an (chargées à la première demande). */
    val qualities: List<fr.hydroscope.app.env.QualityStation> = emptyList(),
    val qualityLoading: Boolean = false,
    val qualityError: String? = null,
    /** Stations macroinvertébrés (I2M2 depuis 3 ans) et poissons (pêches depuis 4 ans). */
    val bioSites: List<fr.hydroscope.app.env.BioSite> = emptyList(),
    val bioLoading: Boolean = false,
    val bioError: String? = null,
    val fishSites: List<fr.hydroscope.app.env.BioSite> = emptyList(),
    val fishLoading: Boolean = false,
    val fishError: String? = null,
)

/** Couches de la carte « Qualité », cumulables. */
enum class QualityLayer(val label: String, val prefix: String) { PHYSICO(tr("Physico-chimie", "Physico-chemistry"), "pc"), MACROINV(tr("Macroinvertébrés", "Macroinvertebrates"), "bio"), POISSONS(tr("Poissons", "Fish"), "fish") }

/** Données affichées sur la carte. */
enum class MapData(val label: String) { RIVIERES(tr("Rivières", "Rivers")), NAPPES(tr("Nappes", "Groundwater")), TEMPERATURE(tr("Température", "Temperature")), ASSECS(tr("Assecs", "Dry beds")), QUALITE(tr("Qualité", "Quality")) }

/** Point générique de la carte : station hydrométrique ou piézomètre. */
internal data class MapPoint(val key: String, val lon: Double, val lat: Double, val active: Boolean?, val color: Color? = null)

class MapViewModel(private val c: AppContainer) : ViewModel() {
    /** Position de la carte gardée ici : au retour d'une fiche, la vue est la même (pas de retour à la France entière). */
    val mapState = MapState(2.4, 46.6, 5.5).also { it.requestFit(FRANCE[0], FRANCE[1], FRANCE[2], FRANCE[3]) }
    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state

    init {
        viewModelScope.launch {
            var pins = c.stations.pins()
            if (pins.isEmpty()) {
                // Premier lancement : le référentiel national n'est pas encore enregistré.
                c.stations.syncReferential(force = false)
                pins = c.stations.pins()
            }
            _state.update {
                it.copy(
                    pins = pins,
                    loading = false,
                    error = if (pins.isEmpty()) tr("Référentiel des stations indisponible (connexion ?). Réessayez plus tard.", "Station directory unavailable (connection?). Try again later.") else null,
                )
            }
        }
    }

    /** Vigilance crues : rechargée si elle date de plus de 10 minutes. */
    fun loadVigilance() {
        val st = _state.value
        val fresh = st.vigilanceAt?.let { java.time.Duration.between(it, java.time.Instant.now()).toMinutes() < 10 } == true
        if (st.vigilanceLoading || (fresh && st.vigilance.isNotEmpty())) return
        _state.update { it.copy(vigilanceLoading = true, vigilanceError = null) }
        viewModelScope.launch {
            val r = runCatching { c.vigicrues.vigilanceShapes() }
            _state.update {
                val list = r.getOrNull()
                if (list.isNullOrEmpty()) {
                    it.copy(
                        vigilanceLoading = false,
                        vigilanceError = tr("Vigilance Vigicrues indisponible pour le moment", "Vigicrues warning unavailable for now") +
                            (r.exceptionOrNull()?.let { e -> " (${e.shortCause()})" } ?: "") + tr(". Réessayez plus tard.", ". Try again later."),
                    )
                } else {
                    it.copy(vigilance = list, vigilanceAt = java.time.Instant.now(), vigilanceLoading = false)
                }
            }
        }
    }

    fun loadOnde() {
        val st = _state.value
        if (st.ondeLoading || st.onde.isNotEmpty()) return
        _state.update { it.copy(ondeLoading = true, ondeError = null) }
        viewModelScope.launch {
            val r = c.onde.latestByStation()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    onde = list, ondeLoading = false,
                    ondeError = if (list.isEmpty()) {
                        tr("Observations ONDE indisponibles pour le moment (Hub'Eau", "ONDE observations unavailable for now (Hub'Eau") +
                            (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + tr("). Réessayez plus tard.", "). Try again later.")
                    } else null,
                )
            }
        }
    }

    fun loadQualities() {
        val st = _state.value
        if (st.qualityLoading || st.qualities.isNotEmpty()) return
        _state.update { it.copy(qualityLoading = true, qualityError = null) }
        viewModelScope.launch {
            val r = c.quality.stations()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    qualities = list, qualityLoading = false,
                    qualityError = if (list.isEmpty()) {
                        tr("Stations de qualité de l'eau indisponibles pour le moment (Hub'Eau", "Water quality stations unavailable for now (Hub'Eau") +
                            (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + tr("). Réessayez plus tard.", "). Try again later.")
                    } else null,
                )
            }
        }
    }

    fun loadBio() {
        val st = _state.value
        if (st.bioLoading || st.bioSites.isNotEmpty()) return
        _state.update { it.copy(bioLoading = true, bioError = null) }
        viewModelScope.launch {
            val r = c.quality.macroinvertebrateSites()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    bioSites = list, bioLoading = false,
                    bioError = if (list.isEmpty()) tr("Stations macroinvertébrés indisponibles pour le moment (Hub'Eau", "Macroinvertebrate stations unavailable for now (Hub'Eau") +
                        (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + ")." else null,
                )
            }
        }
    }

    fun loadFish() {
        val st = _state.value
        if (st.fishLoading || st.fishSites.isNotEmpty()) return
        _state.update { it.copy(fishLoading = true, fishError = null) }
        viewModelScope.launch {
            val r = c.quality.fishSites()
            val list = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            _state.update {
                it.copy(
                    fishSites = list, fishLoading = false,
                    fishError = if (list.isEmpty()) tr("Stations de pêche indisponibles pour le moment (Hub'Eau", "Fishing stations unavailable for now (Hub'Eau") +
                        (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + ")." else null,
                )
            }
        }
    }

    fun loadTemps() {
        val st = _state.value
        if (st.tempLoading || st.temps.isNotEmpty()) return
        _state.update { it.copy(tempLoading = true, tempError = null) }
        viewModelScope.launch {
            val r = c.temperature.stations()
            val all = r.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null }
            // Seules les stations ayant publié des mesures depuis un an sont affichées.
            val act = if (all.isEmpty()) null else c.temperature.active { n, t ->
                _state.update { it.copy(tempProgress = tr("Recherche des stations en service ({0} / {1})…", "Looking for active stations ({0} / {1})…", n, t)) }
            }
            val last = act?.getOrNull()?.associate { a -> a.code to a.lastDay }
            val shown = if (last != null) all.filter { st -> st.code in last } else all
            _state.update {
                it.copy(
                    temps = shown, tempLast = last, tempTotal = all.size, tempLoading = false, tempProgress = null,
                    tempError = when {
                        all.isEmpty() -> tr("Stations de température indisponibles pour le moment (Hub'Eau", "Temperature stations unavailable for now (Hub'Eau") +
                            (r.exceptionOrNull()?.let { e -> " : ${e.shortCause()}" } ?: "") + tr("). Réessayez plus tard.", "). Try again later.")
                        last == null -> tr("Impossible de vérifier quelles stations sont en service (", "Unable to check which stations are active (") +
                            (act?.exceptionOrNull()?.shortCause() ?: "Hub'Eau") + tr(") : toutes sont affichées, beaucoup n'ont plus de mesures.", "): all are shown, many no longer have measurements.")
                        else -> null
                    },
                )
            }
        }
    }

    fun loadPiezos() {
        val st = _state.value
        if (st.piezoLoading || st.piezos.isNotEmpty()) return
        _state.update { it.copy(piezoLoading = true, piezoError = null) }
        viewModelScope.launch {
            val today = java.time.LocalDate.now()
            val res = c.piezo.referential { n, total ->
                _state.update { it.copy(piezoProgress = tr("Téléchargement des piézomètres : {0}", "Downloading piezometers: {0}", n) + (total?.let { t -> " / $t" } ?: "")) }
            }
            val list = res.getOrNull().orEmpty().filter { it.latitude != null && it.longitude != null && it.isActive(today) }
            _state.update {
                it.copy(
                    piezos = list,
                    piezoLoading = false,
                    piezoProgress = null,
                    piezoError = if (list.isEmpty()) tr("Piézomètres indisponibles pour le moment (Hub'Eau). Réessayez plus tard.", "Piezometers unavailable for now (Hub'Eau). Try again later.") else null,
                )
            }
        }
    }
}

/** Emprise de la France métropolitaine (ouest, sud, est, nord). */
internal val FRANCE = doubleArrayOf(-5.2, 41.3, 9.6, 51.1)
