package com.gooseco.gotchbible

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.animation.ValueAnimator
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.gooseco.gotchbible.databinding.ActivityMainBinding
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.emitter.Emitter
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val deckManager = DeckManager()
    private lateinit var soundPlayer: SoundPlayer
    private lateinit var billingManager: BillingManager

    private var shuffledCards: List<Card> = emptyList()
    private var deckSize = DeckSize.FULL
    private var currentCardIndex = 0
    private var highestCardReached = 0
    private var startTime: Long = 0
    private var pausedElapsedTime: Long = 0
    private var isTimerRunning = false
    private var isCountdownRunning = false
    private var isWorkoutComplete = false
    private var isWorkoutIncomplete = false
    private val handler = Handler(Looper.getMainLooper())

    // Portrait and landscape positions for the workout screen. The activity
    // handles rotation itself (see AndroidManifest.xml) so a workout in progress
    // survives it, and swaps these when the window shape changes.
    private val portraitWorkoutConstraints = ConstraintSet()
    private val landscapeWorkoutConstraints = ConstraintSet()

    // While the workout screen is showing, Back asks before leaving it instead
    // of closing the app. On the menu, Back behaves normally (predictive back).
    private val workoutBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            showBackToMenuDialog()
        }
    }

    // Track reps per exercise
    private val repCounts = mutableMapOf<Card.Suit, Int>()
    private val cardsCompleted = mutableSetOf<Int>()
    private val timerRunnable = object : Runnable {
        override fun run() {
            if (isTimerRunning) {
                val elapsedMillis = System.currentTimeMillis() - startTime
                val seconds = (elapsedMillis / 1000) % 60
                val minutes = (elapsedMillis / 1000) / 60
                val deciseconds = (elapsedMillis / 100) % 10
                binding.timerText.text = String.format("%02d:%02d.%d", minutes, seconds, deciseconds)
                handler.postDelayed(this, 100)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableDarkEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        portraitWorkoutConstraints.clone(binding.workoutLayout)
        landscapeWorkoutConstraints.clone(this, R.layout.workout_constraints_land)
        applyWorkoutConstraints(resources.configuration)

        onBackPressedDispatcher.addCallback(this, workoutBackCallback)

        soundPlayer = SoundPlayer(this)
        billingManager = BillingManager(this) { showSupportState() }
        billingManager.connect()
        showSupportState()
        setupClickListeners()

        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable && savedInstanceState == null) intent.getStringExtra("demo")?.let { showDemo(it) }
    }

    override fun onResume() {
        super.onResume()
        if (binding.menuLayout.visibility == View.VISIBLE) refreshHome()
    }

    /** Home screen: the support button, or a supporter star once they have supported. */
    private fun showSupportState() {
        val donated = BillingManager.isDonated(this)
        binding.supportButton.visibility = if (donated) View.GONE else View.VISIBLE
        binding.supporterBadge.visibility = if (donated) View.VISIBLE else View.GONE
    }

    /** Home screen: the exercise on each suit tile and the best time so far. */
    private fun refreshHome() {
        binding.tileClubsExercise.text = exerciseFor(Card.Suit.CLUBS)
        binding.tileHeartsExercise.text = exerciseFor(Card.Suit.HEARTS)
        binding.tileSpadesExercise.text = exerciseFor(Card.Suit.SPADES)
        binding.tileDiamondsExercise.text = exerciseFor(Card.Suit.DIAMONDS)
        val best = WorkoutStorage.getWorkouts(this, deckSize.cards).firstOrNull()
        binding.deckSizeInfo.text = when (deckSize) {
            DeckSize.FULL -> "52 cards, 364 reps"
            DeckSize.HALF -> "26 random cards, about 182 reps"
            DeckSize.QUARTER -> "13 random cards, about 91 reps"
        }
        if (best != null) {
            binding.bestTimeText.text = "Your best ${deckSize.label.lowercase()}: ${formatTime(best.durationMillis)}"
            binding.bestTimeText.visibility = View.VISIBLE
        } else {
            binding.bestTimeText.visibility = View.GONE
        }
    }

    /** Tapping a suit tile on the home screen renames its exercise. */
    private fun showExerciseDialog(suit: Card.Suit) {
        val density = resources.displayMetrics.density
        val input = com.google.android.material.textfield.TextInputEditText(this).apply {
            setText(exerciseFor(suit))
            setSelection(text?.length ?: 0)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            isSingleLine = true
            contentDescription = "${suitName(suit)} exercise"
        }
        val box = android.widget.FrameLayout(this).apply {
            val pad = (24 * density).toInt()
            setPadding(pad, (8 * density).toInt(), pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("${suitName(suit)} exercise")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    getSharedPreferences("GotchBible", Context.MODE_PRIVATE).edit()
                        .putString(suit.name, name).apply()
                    refreshHome()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
        input.requestFocus()
    }

    private fun suitName(suit: Card.Suit) = suit.name.lowercase().replaceFirstChar { it.uppercase() }

    private fun exerciseFor(suit: Card.Suit): String {
        val prefs = getSharedPreferences("GotchBible", Context.MODE_PRIVATE)
        val default = when (suit) {
            Card.Suit.CLUBS -> "Push-up"
            Card.Suit.HEARTS -> "Squat"
            Card.Suit.SPADES -> "Sit-up"
            Card.Suit.DIAMONDS -> "Burpee"
        }
        return prefs.getString(suit.name, default) ?: default
    }

    private fun formatTime(millis: Long): String =
        String.format("%02d:%02d", (millis / 1000) / 60, (millis / 1000) % 60)

    // The whole window (status bar area included) takes the suit's colour
    // during a workout and fades between colours from card to card.
    private var backgroundAnimator: ValueAnimator? = null
    private var currentBackground = 0

    private fun setScreenColor(color: Int, animate: Boolean) {
        backgroundAnimator?.cancel()
        if (!animate || currentBackground == 0 || currentBackground == color) {
            currentBackground = color
            binding.rootLayout.setBackgroundColor(color)
            return
        }
        backgroundAnimator = ValueAnimator.ofArgb(currentBackground, color).apply {
            duration = 250
            addUpdateListener {
                currentBackground = it.animatedValue as Int
                binding.rootLayout.setBackgroundColor(currentBackground)
            }
            start()
        }
    }

    private fun slate() = ContextCompat.getColor(this, R.color.dark_background)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyWorkoutConstraints(newConfig)
    }

    private fun applyWorkoutConstraints(config: Configuration) {
        val landscape = config.screenWidthDp > config.screenHeightDp
        val set = if (landscape) landscapeWorkoutConstraints else portraitWorkoutConstraints
        set.applyTo(binding.workoutLayout)
    }

    private fun setupClickListeners() {
        binding.startButton.setOnClickListener {
            showWorkoutScreen()
            startNewDeck()
        }

        binding.tileClubs.setOnClickListener { showExerciseDialog(Card.Suit.CLUBS) }
        binding.tileHearts.setOnClickListener { showExerciseDialog(Card.Suit.HEARTS) }
        binding.tileSpades.setOnClickListener { showExerciseDialog(Card.Suit.SPADES) }
        binding.tileDiamonds.setOnClickListener { showExerciseDialog(Card.Suit.DIAMONDS) }

        val prefs = getSharedPreferences("GotchBible", Context.MODE_PRIVATE)
        deckSize = DeckSize.of(prefs.getInt("deck_size", 52))
        binding.deckSizeGroup.check(
            when (deckSize) {
                DeckSize.FULL -> R.id.deckFull
                DeckSize.HALF -> R.id.deckHalf
                DeckSize.QUARTER -> R.id.deckQuarter
            }
        )
        binding.deckSizeGroup.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            deckSize = when (id) {
                R.id.deckHalf -> DeckSize.HALF
                R.id.deckQuarter -> DeckSize.QUARTER
                else -> DeckSize.FULL
            }
            prefs.edit().putInt("deck_size", deckSize.cards).apply()
            refreshHome()
        }

        binding.pastWorkoutsButton.setOnClickListener {
            startActivity(Intent(this, PastWorkoutsActivity::class.java))
        }


        binding.supportButton.setOnClickListener { billingManager.launchPurchaseFlow() }

        binding.workoutLayout.setOnClickListener {
            if (!isCountdownRunning && !isWorkoutComplete && currentCardIndex < shuffledCards.size) {
                showNextCard()
            }
        }

        binding.backButton.setOnClickListener {
            showPreviousCard()
        }

        binding.endButton.setOnClickListener {
            showEndWorkoutDialog()
        }

        binding.backToMenuButton.setOnClickListener {
            showBackToMenuDialog()
        }
    }

    private fun showMenuScreen() {
        isTimerRunning = false
        handler.removeCallbacks(timerRunnable)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding.menuLayout.visibility = View.VISIBLE
        binding.workoutLayout.visibility = View.GONE
        setScreenColor(slate(), animate = false)
        workoutBackCallback.isEnabled = false
        refreshHome()
    }

    private fun showWorkoutScreen() {
        binding.menuLayout.visibility = View.GONE
        binding.workoutLayout.visibility = View.VISIBLE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        workoutBackCallback.isEnabled = true
    }

    private fun startNewDeck() {
        shuffledCards = deckManager.shuffle().take(deckSize.cards)
        currentCardIndex = 0
        highestCardReached = 0
        isWorkoutComplete = false
        isWorkoutIncomplete = false

        repCounts.clear()
        Card.Suit.values().forEach { repCounts[it] = 0 }
        cardsCompleted.clear()

        binding.timerText.text = "00:00.0"
        binding.progressText.text = "Get ready"
        binding.deckProgress.filled = 0
        showPlayingViews()
        binding.instructionText.visibility = View.GONE
        binding.buttonLayout.visibility = View.INVISIBLE

        startCountdown()
    }

    private fun startCountdown() {
        isCountdownRunning = true
        setScreenColor(slate(), animate = false)
        binding.suitWatermark.visibility = View.GONE
        binding.exerciseText.text = "Get ready"
        binding.cardNameText.text = " "

        var count = 3

        fun showCount() {
            if (count > 0) {
                soundPlayer.playCountdown()

                binding.repsText.alpha = 0f
                binding.repsText.scaleX = 0.5f
                binding.repsText.scaleY = 0.5f
                binding.repsText.text = count.toString()

                binding.repsText.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(300)
                    .withEndAction {
                        handler.postDelayed({
                            count--
                            showCount()
                        }, 700)
                    }
                    .start()
            } else {
                isCountdownRunning = false

                startTime = System.currentTimeMillis()
                isTimerRunning = true
                handler.post(timerRunnable)

                binding.instructionText.visibility = View.VISIBLE
                binding.buttonLayout.visibility = View.VISIBLE
                binding.suitWatermark.visibility = View.VISIBLE

                displayCurrentCard()
            }
        }

        showCount()
    }

    /** The views of a card in play (the summary hidden). */
    private fun showPlayingViews() {
        binding.summaryScrollView.visibility = View.GONE
        binding.backToMenuButton.visibility = View.GONE
        binding.cardDisplay.visibility = View.VISIBLE
        binding.timerText.visibility = View.VISIBLE
        binding.progressText.visibility = View.VISIBLE
        binding.deckProgress.visibility = View.VISIBLE
        binding.suitWatermark.visibility = View.VISIBLE
        binding.instructionText.visibility = View.VISIBLE
        binding.buttonLayout.visibility = View.VISIBLE
    }

    private fun showNextCard() {
        if (currentCardIndex < shuffledCards.size - 1) {
            if (!cardsCompleted.contains(currentCardIndex)) {
                val currentCard = shuffledCards[currentCardIndex]
                repCounts[currentCard.suit] = repCounts[currentCard.suit]!! + currentCard.rank.value
                cardsCompleted.add(currentCardIndex)
            }

            soundPlayer.playClick()

            currentCardIndex++
            if (currentCardIndex > highestCardReached) {
                highestCardReached = currentCardIndex
            }
            displayCurrentCard()
        } else if (currentCardIndex == shuffledCards.size - 1) {
            if (!cardsCompleted.contains(currentCardIndex)) {
                val currentCard = shuffledCards[currentCardIndex]
                repCounts[currentCard.suit] = repCounts[currentCard.suit]!! + currentCard.rank.value
                cardsCompleted.add(currentCardIndex)
            }

            isWorkoutComplete = true
            isTimerRunning = false
            val elapsedMillis = System.currentTimeMillis() - startTime
            val seconds = (elapsedMillis / 1000) % 60
            val minutes = (elapsedMillis / 1000) / 60
            val timeString = String.format("%02d:%02d", minutes, seconds)

            val workout = WorkoutRecord(
                timestamp = startTime,
                durationMillis = elapsedMillis,
                clubsReps = repCounts[Card.Suit.CLUBS] ?: 0,
                heartsReps = repCounts[Card.Suit.HEARTS] ?: 0,
                spadesReps = repCounts[Card.Suit.SPADES] ?: 0,
                diamondsReps = repCounts[Card.Suit.DIAMONDS] ?: 0,
                clubsExercise = exerciseFor(Card.Suit.CLUBS),
                heartsExercise = exerciseFor(Card.Suit.HEARTS),
                spadesExercise = exerciseFor(Card.Suit.SPADES),
                diamondsExercise = exerciseFor(Card.Suit.DIAMONDS),
                cardCount = shuffledCards.size
            )
            WorkoutStorage.saveWorkout(this, workout)
            val rank = WorkoutStorage.getWorkouts(this, workout.cardCount)
                .indexOfFirst { it.timestamp == workout.timestamp && it.durationMillis == workout.durationMillis }
                .takeIf { it >= 0 }?.plus(1)
            val title = when (DeckSize.of(shuffledCards.size)) {
                DeckSize.FULL -> "That's the deck."
                DeckSize.HALF -> "That's half the deck."
                DeckSize.QUARTER -> "That's a quarter deck."
            }
            showSummary(title, timeString, completionLine(rank))

            soundPlayer.playCelebration()
            showCelebration()
        }
    }

    /** "Fastest deck ever! 364 reps." or "2nd fastest. 364 reps." */
    private fun completionLine(rank: Int?): String {
        val reps = "${repCounts.values.sum()} reps."
        return when (rank) {
            1 -> "Your fastest yet! $reps"
            null -> reps
            else -> "${ordinal(rank)} fastest. $reps"
        }
    }

    private fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
            1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th"
        }
        return "$n$suffix"
    }

    /** Shows the summary: a title, the time, one line under it and the reps per suit. */
    private fun showSummary(title: String, timeString: String, message: String) {
        setScreenColor(slate(), animate = true)
        binding.cardDisplay.visibility = View.GONE
        binding.instructionText.visibility = View.GONE
        binding.timerText.visibility = View.GONE
        binding.progressText.visibility = View.GONE
        binding.deckProgress.visibility = View.GONE
        binding.suitWatermark.visibility = View.GONE
        binding.buttonLayout.visibility = View.GONE
        binding.summaryScrollView.visibility = View.VISIBLE
        binding.backToMenuButton.visibility = View.VISIBLE

        binding.congratsTitle.text = title
        binding.summaryTime.text = timeString
        binding.completionMessage.text = message

        binding.summaryClubsExercise.text = exerciseFor(Card.Suit.CLUBS)
        binding.summaryClubsReps.text = "${repCounts[Card.Suit.CLUBS] ?: 0}"
        binding.summaryHeartsExercise.text = exerciseFor(Card.Suit.HEARTS)
        binding.summaryHeartsReps.text = "${repCounts[Card.Suit.HEARTS] ?: 0}"
        binding.summarySpadesExercise.text = exerciseFor(Card.Suit.SPADES)
        binding.summarySpadesReps.text = "${repCounts[Card.Suit.SPADES] ?: 0}"
        binding.summaryDiamondsExercise.text = exerciseFor(Card.Suit.DIAMONDS)
        binding.summaryDiamondsReps.text = "${repCounts[Card.Suit.DIAMONDS] ?: 0}"
    }

    /**
     * Debug builds only: `am start ... --es demo <scene>` opens on a screen with
     * a fixed deck and time, for the store screenshot workflows (scenes in
     * .github/app.env): menu, card, complete, history.
     */
    private fun showDemo(scene: String) {
        val deck = deckManager.getDeck().shuffled(java.util.Random(52))
        when (scene) {
            "card" -> {
                shuffledCards = deck
                currentCardIndex = 17
                highestCardReached = 17
                isWorkoutComplete = false
                showWorkoutScreen()
                showPlayingViews()
                displayCurrentCard()
                binding.timerText.text = "07:42.3"
            }
            "complete" -> {
                shuffledCards = deck
                Card.Suit.values().forEach { repCounts[it] = 91 }
                isWorkoutComplete = true
                showWorkoutScreen()
                showSummary("That's the deck.", "21:37", completionLine(2))
                showCelebration()
            }
            "history" -> {
                getSharedPreferences("GotchBible", Context.MODE_PRIVATE).edit().remove("workouts").commit()
                val day = 24L * 60 * 60 * 1000
                val now = System.currentTimeMillis()
                listOf(1297L, 1342L, 1418L, 1465L, 1533L, 1610L).forEachIndexed { i, secs ->
                    WorkoutStorage.saveWorkout(
                        this,
                        WorkoutRecord(
                            timestamp = now - (i * 3 + 1) * day, durationMillis = secs * 1000,
                            clubsReps = 91, heartsReps = 91, spadesReps = 91, diamondsReps = 91,
                            clubsExercise = "Push-up", heartsExercise = "Squat",
                            spadesExercise = "Sit-up", diamondsExercise = "Burpee"
                        )
                    )
                }
                startActivity(Intent(this, PastWorkoutsActivity::class.java))
            }
        }
    }

    private fun showCelebration() {
        val party = Party(
            speed = 0f,
            maxSpeed = 30f,
            damping = 0.9f,
            spread = 360,
            colors = listOf(0xffffff, 0xd9574f, 0x5f9a73, 0xd98247, 0x7f9cc6),
            emitter = Emitter(duration = 3, TimeUnit.SECONDS).max(300),
            position = Position.Relative(0.5, 0.3)
        )
        binding.konfettiView.start(party)
    }

    private fun displayCurrentCard() {
        val card = shuffledCards[currentCardIndex]

        setScreenColor(ContextCompat.getColor(this, suitColor(card.suit)), animate = true)
        binding.suitWatermark.setImageResource(suitIcon(card.suit))

        binding.repsText.text = card.rank.value.toString()
        binding.exerciseText.text = exerciseFor(card.suit)
        binding.cardNameText.text = cardName(card)
        binding.cardDisplay.contentDescription =
            "${card.rank.value} ${exerciseFor(card.suit)}, ${cardName(card)}"

        binding.progressText.text = "Card ${currentCardIndex + 1} of ${shuffledCards.size}"
        binding.deckProgress.total = shuffledCards.size
        binding.deckProgress.filled = currentCardIndex + 1

        binding.cardDisplay.alpha = 0f
        binding.cardDisplay.translationY = 24f * resources.displayMetrics.density
        binding.cardDisplay.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(200)
            .start()
    }

    private fun suitColor(suit: Card.Suit) = when (suit) {
        Card.Suit.CLUBS -> R.color.suit_clubs
        Card.Suit.HEARTS -> R.color.suit_hearts
        Card.Suit.SPADES -> R.color.suit_spades
        Card.Suit.DIAMONDS -> R.color.suit_diamonds
    }

    private fun suitIcon(suit: Card.Suit) = when (suit) {
        Card.Suit.CLUBS -> R.drawable.ic_suit_clubs
        Card.Suit.HEARTS -> R.drawable.ic_suit_hearts
        Card.Suit.SPADES -> R.drawable.ic_suit_spades
        Card.Suit.DIAMONDS -> R.drawable.ic_suit_diamonds
    }

    /** "Queen of hearts", "7 of clubs" */
    private fun cardName(card: Card): String {
        val rank = when (card.rank) {
            Card.Rank.ACE -> "Ace"
            Card.Rank.JACK -> "Jack"
            Card.Rank.QUEEN -> "Queen"
            Card.Rank.KING -> "King"
            else -> card.rank.display
        }
        return "$rank of ${card.suit.name.lowercase()}"
    }

    private fun showPreviousCard() {
        if (currentCardIndex > 0) {
            currentCardIndex--
            displayCurrentCard()
        }
    }

    private fun showEndWorkoutDialog() {
        isTimerRunning = false
        pausedElapsedTime = System.currentTimeMillis() - startTime

        AlertDialog.Builder(this)
            .setTitle("End Workout")
            .setMessage("Are you sure you want to end your workout? This will not be saved to your workout history.")
            .setPositiveButton("Yes") { _, _ -> endWorkoutEarly() }
            .setNegativeButton("No") { _, _ ->
                startTime = System.currentTimeMillis() - pausedElapsedTime
                isTimerRunning = true
                handler.post(timerRunnable)
            }
            .setCancelable(false)
            .show()
    }

    private fun endWorkoutEarly() {
        if (!cardsCompleted.contains(currentCardIndex)) {
            val currentCard = shuffledCards[currentCardIndex]
            repCounts[currentCard.suit] = repCounts[currentCard.suit]!! + currentCard.rank.value
            cardsCompleted.add(currentCardIndex)
        }

        isWorkoutComplete = true
        isWorkoutIncomplete = true
        val elapsedMillis = pausedElapsedTime
        val seconds = (elapsedMillis / 1000) % 60
        val minutes = (elapsedMillis / 1000) / 60
        val timeString = String.format("%02d:%02d", minutes, seconds)

        showSummary("Workout ended", timeString, "Cards: ${cardsCompleted.size}/${shuffledCards.size}")
    }

    private fun showBackToMenuDialog() {
        // Ignore during the 3-2-1 countdown: the timer hasn't started yet.
        if (isCountdownRunning) return
        if (!isWorkoutComplete) {
            isTimerRunning = false
            pausedElapsedTime = System.currentTimeMillis() - startTime

            AlertDialog.Builder(this)
                .setTitle("Back to Menu")
                .setMessage("Are you sure you want to go back to the menu? Your current workout will not be saved.")
                .setPositiveButton("Yes") { _, _ -> showMenuScreen() }
                .setNegativeButton("No") { _, _ ->
                    startTime = System.currentTimeMillis() - pausedElapsedTime
                    isTimerRunning = true
                    handler.post(timerRunnable)
                }
                .setCancelable(false)
                .show()
        } else {
            showMenuScreen()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isTimerRunning = false
        handler.removeCallbacks(timerRunnable)
        soundPlayer.release()
        billingManager.disconnect()
    }
}
