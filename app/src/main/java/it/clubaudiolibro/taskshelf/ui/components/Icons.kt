package it.clubaudiolibro.taskshelf.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

/** Le icone tra cui scegliere per una lista; nel database resta solo il nome. */
object ListIcons {
    data class Entry(val key: String, val label: String, val image: ImageVector)

    val all = listOf(
        Entry("list", "Elenco", Icons.AutoMirrored.Rounded.List),
        Entry("check", "Spunta", Icons.Rounded.CheckCircle),
        Entry("cart", "Carrello", Icons.Rounded.ShoppingCart),
        Entry("place", "Luogo", Icons.Rounded.Place),
        Entry("home", "Casa", Icons.Rounded.Home),
        Entry("work", "Lavoro", Icons.Rounded.Work),
        Entry("gift", "Regalo", Icons.Rounded.CardGiftcard),
        Entry("flight", "Viaggio", Icons.Rounded.Flight),
        Entry("book", "Libro", Icons.AutoMirrored.Rounded.MenuBook),
        Entry("audio", "Cuffie", Icons.Rounded.Headphones),
        Entry("movie", "Film", Icons.Rounded.Movie),
        Entry("food", "Cibo", Icons.Rounded.Restaurant),
        Entry("gym", "Palestra", Icons.Rounded.FitnessCenter),
        Entry("health", "Cuore", Icons.Rounded.Favorite),
        Entry("money", "Soldi", Icons.Rounded.Payments),
        Entry("car", "Auto", Icons.Rounded.DirectionsCar),
        Entry("pet", "Animali", Icons.Rounded.Pets),
        Entry("school", "Studio", Icons.Rounded.School),
        Entry("tools", "Attrezzi", Icons.Rounded.Build),
        Entry("idea", "Idea", Icons.Rounded.Lightbulb),
    )

    fun of(key: String): ImageVector = (all.find { it.key == key } ?: all.first()).image
}
