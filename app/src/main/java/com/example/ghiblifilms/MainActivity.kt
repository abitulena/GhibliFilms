package com.example.ghiblifilms

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ghiblifilms.ui.theme.GhibliFilmsTheme
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GhibliFilmsTheme {
                GhibliApp()
            }
        }
    }
}

data class Film(
    val id: String,
    val title: String,
    val description: String,
    val director: String,
    val producer: String,
    val release_date: String,
    val rt_score: String,
    val image: String,
    val movie_banner: String
)

data class FilmListUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val films: List<Film> = emptyList(),
    val searchQuery: String = "",
    val selectedDirector: String? = null
) {
    val isError: Boolean get() = error != null
    val isEmpty: Boolean get() = !isLoading && !isError && films.isEmpty()
    val isSuccess: Boolean get() = !isLoading && !isError && films.isNotEmpty()

    val filteredFilms: List<Film>
        get() {
            var result = films
            if (searchQuery.isNotBlank()) {
                result = result.filter {
                    it.title.contains(searchQuery, ignoreCase = true) ||
                            it.description.contains(searchQuery, ignoreCase = true)
                }
            }
            if (selectedDirector != null) {
                result = result.filter { it.director == selectedDirector }
            }
            return result
        }

    val availableDirectors: List<String>
        get() = films.map { it.director }.distinct().sorted()
}

sealed class FilmDetailUiState {
    object Loading : FilmDetailUiState()
    data class Error(val message: String) : FilmDetailUiState()
    data class Success(val film: Film) : FilmDetailUiState()
}

interface GhibliApiService {
    @GET("films")
    suspend fun getFilms(): List<Film>

    @GET("films/{id}")
    suspend fun getFilmById(@Path("id") id: String): Film
}

object RetrofitInstance {
    private const val BASE_URL = "https://ghibliapi.vercel.app/"

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val api: GhibliApiService by lazy {
        retrofit.create(GhibliApiService::class.java)
    }
}

class GhibliRepository {
    private val api = RetrofitInstance.api

    suspend fun getFilms(): List<Film> {
        return try {
            api.getFilms()
        } catch (e: Exception) {
            throw e
        }
    }

    suspend fun getFilmById(id: String): Film {
        return try {
            api.getFilmById(id)
        } catch (e: Exception) {
            throw e
        }
    }
}

class FilmListViewModel : ViewModel() {
    var uiState by mutableStateOf(FilmListUiState(isLoading = true))
        private set

    private val repository = GhibliRepository()

    init {
        loadFilms()
    }

    fun loadFilms() {
        viewModelScope.launch {
            uiState = uiState.copy(isLoading = true, error = null)
            try {
                val films = repository.getFilms()
                uiState = uiState.copy(
                    isLoading = false,
                    films = films,
                    error = null
                )
            } catch (e: Exception) {
                uiState = uiState.copy(
                    isLoading = false,
                    error = e.message ?: "Ошибка загрузки фильмов"
                )
            }
        }
    }

    fun onSearchChange(query: String) {
        uiState = uiState.copy(searchQuery = query)
    }

    fun onDirectorFilterChange(director: String?) {
        uiState = uiState.copy(selectedDirector = director)
    }

    fun getFilmById(id: String): Film? {
        return uiState.films.find { it.id == id }
    }
}

class FilmDetailViewModel : ViewModel() {
    var uiState by mutableStateOf<FilmDetailUiState>(FilmDetailUiState.Loading)
        private set

    private val repository = GhibliRepository()

    fun loadFilmDetail(filmId: String) {
        viewModelScope.launch {
            uiState = FilmDetailUiState.Loading
            try {
                val film = repository.getFilmById(filmId)
                uiState = FilmDetailUiState.Success(film)
            } catch (e: Exception) {
                uiState = FilmDetailUiState.Error(e.message ?: "Ошибка загрузки деталей")
            }
        }
    }
}

@Composable
fun GhibliApp() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "film_list"
    ) {
        composable("film_list") {
            FilmListScreen(
                onFilmClick = { filmId ->
                    navController.navigate("film_detail/$filmId")
                }
            )
        }
        composable(
            route = "film_detail/{filmId}",
            arguments = listOf(navArgument("filmId") { type = NavType.StringType })
        ) { backStackEntry ->
            val filmId = backStackEntry.arguments?.getString("filmId")
            if (filmId != null) {
                FilmDetailScreen(
                    filmId = filmId,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilmListScreen(
    onFilmClick: (String) -> Unit,
    viewModel: FilmListViewModel = viewModel()
) {
    val uiState = viewModel.uiState
    val filteredFilms = uiState.filteredFilms
    var showFilters by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Studio Ghibli Films") }) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Поиск по названию или описанию...") },
                singleLine = true
            )

            Button(
                onClick = { showFilters = !showFilters },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showFilters) "Скрыть фильтры" else "Показать фильтры")
            }

            if (showFilters && uiState.isSuccess) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Фильтр по режиссёру:",
                        fontWeight = FontWeight.Medium
                    )
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = uiState.selectedDirector == null,
                                onClick = { viewModel.onDirectorFilterChange(null) },
                                label = { Text("Все") }
                            )
                        }
                        items(uiState.availableDirectors) { director ->
                            FilterChip(
                                selected = uiState.selectedDirector == director,
                                onClick = { viewModel.onDirectorFilterChange(director) },
                                label = { Text(director) }
                            )
                        }
                    }
                }
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Загрузка фильмов...")
                        }
                    }
                }

                uiState.isError -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Ошибка: ${uiState.error}",
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = { viewModel.loadFilms() }) {
                                Text("Повторить")
                            }
                        }
                    }
                }

                filteredFilms.isEmpty() && !uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Фильмы не найдены",
                                fontSize = MaterialTheme.typography.titleMedium.fontSize,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            if (uiState.searchQuery.isNotBlank() || uiState.selectedDirector != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(onClick = {
                                    viewModel.onSearchChange("")
                                    viewModel.onDirectorFilterChange(null)
                                }) {
                                    Text("Сбросить фильтры")
                                }
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = filteredFilms,
                            key = { it.id }
                        ) { film ->
                            FilmCard(
                                film = film,
                                onClick = { onFilmClick(film.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FilmCard(
    film: Film,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = film.title,
                fontWeight = FontWeight.Bold,
                fontSize = MaterialTheme.typography.titleMedium.fontSize
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Режиссёр: ${film.director}",
                fontSize = MaterialTheme.typography.bodySmall.fontSize
            )
            Text(
                text = "Год выпуска: ${film.release_date}",
                fontSize = MaterialTheme.typography.bodySmall.fontSize
            )
            Text(
                text = "Рейтинг: ${film.rt_score}",
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilmDetailScreen(
    filmId: String,
    onBack: () -> Unit,
    viewModel: FilmDetailViewModel = viewModel()
) {
    val uiState = viewModel.uiState

    androidx.compose.runtime.LaunchedEffect(filmId) {
        viewModel.loadFilmDetail(filmId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Детали фильма") },
                navigationIcon = {
                    Button(onClick = onBack) {
                        Text("Назад")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            when (uiState) {
                is FilmDetailUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Загрузка деталей...")
                        }
                    }
                }

                is FilmDetailUiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Ошибка: ${uiState.message}",
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = { viewModel.loadFilmDetail(filmId) }) {
                                Text("Повторить")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = onBack) {
                                Text("Назад")
                            }
                        }
                    }
                }

                is FilmDetailUiState.Success -> {
                    val film = uiState.film
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = film.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )

                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DetailRow("Режиссёр", film.director)
                                DetailRow("Продюсер", film.producer)
                                DetailRow("Дата выпуска", film.release_date)
                                DetailRow("Рейтинг", film.rt_score)
                            }
                        }

                        Text(
                            text = "Описание:",
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        )
                        Text(text = film.description)
                    }
                }
            }
        }
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(text = value)
    }
}