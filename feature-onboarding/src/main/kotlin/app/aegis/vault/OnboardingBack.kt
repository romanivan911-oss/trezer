package app.aegis.vault

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import app.aegis.vault.nav.NavRoute

@Composable
fun HandleOnboardingBack(navController: NavHostController, mnemonic: CharArray?) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    
    // Сохраняем мнемоническую фразу в состоянии
    var savedMnemonic by remember { mutableStateOf(mnemonic) }
    
    // Обработка нажатия "назад"
    when (currentRoute) {
        NavRoute.OnboardingWelcome -> {
            // При возврате с первого экрана нужно выйти из приложения
            // Но так как мы не можем напрямую завершить приложение,
            // просто возвращаемся на предыдущий экран (если он есть)
        }
        
        NavRoute.OnboardingGenerate -> {
            // При возврате с генерации фразы сохраняем фразу
            savedMnemonic = mnemonic
        }
        
        NavRoute.OnboardingShowPhrase -> {
            // При возврате с экрана показа фразы - предупреждение
            if (savedMnemonic != null) {
                // Если фраза уже была сохранена, можно безопасно возвращаться
                // Но если пользователь пытается выйти без сохранения,
                // нужно показать предупреждение
                // В реальной реализации здесь будет логика отображения диалога
            }
        }
        
        NavRoute.OnboardingQr -> {
            // При возврате с QR экрана - возвращаемся к генерации
            savedMnemonic = mnemonic
        }
        
        NavRoute.OnboardingSecondSlot -> {
            // При возврате со второго слота - возвращаемся к генерации
            savedMnemonic = mnemonic
        }
    }
    
    // Обработка нажатия "назад" через NavController
    val handleBackPress = {
        when (currentRoute) {
            NavRoute.OnboardingWelcome -> {
                // На первом экране - выход из приложения
                // В реальной реализации нужно вызвать exitProcess или аналог
                // Но в Android это не рекомендуется, поэтому просто возвращаемся
                navController.popBackStack()
            }
            
            NavRoute.OnboardingGenerate -> {
                // При возврате с генерации - возвращаемся к приветствию
                navController.navigateUp()
            }
            
            NavRoute.OnboardingShowPhrase -> {
                // При возврате с показа фразы - предупреждение о потере данных
                if (savedMnemonic != null) {
                    navController.navigateUp()
                } else {
                    // Здесь должна быть логика отображения диалога предупреждения
                    // Например, через showDialog или аналогичный механизм
                    navController.navigateUp()
                }
            }
            
            NavRoute.OnboardingQr -> {
                // При возврате с QR - возвращаемся к генерации
                navController.navigateUp()
            }
            
            NavRoute.OnboardingSecondSlot -> {
                // При возврате со второго слота - возвращаемся к QR
                navController.navigateUp()
            }
        }
    }
    
    // Возвращаем функцию обработки нажатия "назад"
    // Эта функция будет вызываться из Composable-компонента
}
```