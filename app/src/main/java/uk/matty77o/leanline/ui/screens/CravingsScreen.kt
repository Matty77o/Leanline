package uk.matty77o.leanline.ui.screens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.data.Dates
import uk.matty77o.leanline.ui.AppCard
import uk.matty77o.leanline.ui.CardTitle
import uk.matty77o.leanline.ui.LocalNav
import uk.matty77o.leanline.ui.Muted
import uk.matty77o.leanline.ui.Note
import uk.matty77o.leanline.ui.OneUi
import uk.matty77o.leanline.ui.Route
import uk.matty77o.leanline.ui.SubPage
import uk.matty77o.leanline.ui.mealForNow
@Composable
fun CravingsScreen() {
 val nav=LocalNav.current
 var phase by remember { mutableIntStateOf(0) }
 var challenge by remember { mutableStateOf("breathing") }
 var breaths by remember { mutableIntStateOf(0) }
 var urge by remember { mutableFloatStateOf(6f) }
 SubPage("Craving Quest",{nav.pop()},"A small pause to help you decide what you need — no guilt, no food rules.") {
  item {
   AppCard {
    CardTitle("First, a quick check","Step 1 of 3")
    Text("Does this feel like physical hunger?",style=MaterialTheme.typography.titleMedium)
    Text("Hunger can show up as an empty stomach, low energy, difficulty concentrating or simply feeling ready for a meal. Cravings can happen too — both deserve kindness.",color=Muted,style=MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(16.dp))
    Button(onClick={phase=3},modifier=Modifier.fillMaxWidth()){Text("Yes — I think I'm hungry")}
    OutlinedButton(onClick={phase=1},modifier=Modifier.fillMaxWidth()){Text("Not sure")}
    OutlinedButton(onClick={phase=1},modifier=Modifier.fillMaxWidth()){Text("It's more of an urge or craving")}
    Note("If you're hungry, it's absolutely fine to eat now. You don't have to complete a game first.")
   }
  }
  if(phase==1) item {
   AppCard {
    CardTitle("Choose your mini challenge","Step 2 of 3")
    Text("Pick one gentle reset. This is a pause, not a test of willpower.",style=MaterialTheme.typography.bodyMedium,color=Muted)
    Spacer(Modifier.height(12.dp))
    OutlinedButton(onClick={challenge="breathing";breaths=0},modifier=Modifier.fillMaxWidth()){Text(if(challenge=="breathing") "✓ Five slow breaths" else "Five slow breaths")}
    OutlinedButton(onClick={challenge="grounding"},modifier=Modifier.fillMaxWidth()){Text(if(challenge=="grounding") "✓ 5-4-3-2-1 grounding" else "5-4-3-2-1 grounding")}
    OutlinedButton(onClick={challenge="distraction"},modifier=Modifier.fillMaxWidth()){Text(if(challenge=="distraction") "✓ Change the scene" else "Change the scene")}
    Spacer(Modifier.height(10.dp))
    when(challenge){
     "breathing" -> {
      Text("Breathe in gently, then breathe out a little longer. Repeat at your own pace.",style=MaterialTheme.typography.bodyMedium)
      Text("$breaths of 5 breaths",style=MaterialTheme.typography.titleLarge,color=OneUi.Purple,modifier=Modifier.padding(vertical=10.dp))
      Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
       OutlinedButton(onClick={breaths=(breaths-1).coerceAtLeast(0)},enabled=breaths>0){Text("Undo")}
       Button(onClick={breaths=(breaths+1).coerceAtMost(5)},enabled=breaths<5){Text("Breath done")}
      }
     }
     "grounding" -> Text("Find 5 things you can see, 4 you can feel, 3 you can hear, 2 you can smell and 1 you can taste. Take your time.",style=MaterialTheme.typography.bodyMedium)
     else -> Text("Choose a small change of scene: put on one favourite song, step outside for fresh air, message someone, or do a quick puzzle.",style=MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(12.dp))
    Button(onClick={phase=2},enabled=challenge!="breathing"||breaths>=5,modifier=Modifier.fillMaxWidth()){Text("I've done my reset")}
   }
  }
  if(phase==2) item {
   AppCard {
    CardTitle("How are you feeling now?","Step 3 of 3")
    Text("If you want to, rate how strong the urge feels. There is no target score and no right answer.",style=MaterialTheme.typography.bodyMedium,color=Muted)
    Text("Urge strength: ${urge.toInt()} / 10",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(top=14.dp))
    Slider(value=urge,onValueChange={urge=it},valueRange=1f..10f,steps=8)
    Button(onClick={phase=3},modifier=Modifier.fillMaxWidth()){Text("Finish check-in")}
    Note("A craving can still be there after a reset. You haven't failed.")
   }
  }
  if(phase==3) item {
   AppCard {
    CardTitle("Your next move","No wrong choice")
    Text("What would help you most right now?",style=MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(10.dp))
    Button(onClick={nav.push(Route.AddFood(mealForNow(),Dates.today()))},modifier=Modifier.fillMaxWidth()){Text("I'm hungry — choose something satisfying")}
    OutlinedButton(onClick={phase=0;breaths=0;urge=6f},modifier=Modifier.fillMaxWidth()){Text("The urge has eased — back to my day")}
    OutlinedButton(onClick={phase=1},modifier=Modifier.fillMaxWidth()){Text("Still have the urge — try another reset")}
    Note("Eating is never a failed attempt. If you choose a snack, sit down, enjoy it and move on without needing to compensate later.")
    Note("If cravings feel frequent, distressing or hard to control, consider whether meals are satisfying enough and whether stress, sleep or overly strict targets are contributing. A healthcare professional or registered dietitian can help if this is becoming difficult.")
   }
  }
 }
}