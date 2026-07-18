package com.example.guardianai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.guardianai.ui.theme.GuardianAITheme
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
import java.util.regex.Pattern

data class EmergencyContact(val name: String, val phone: String, val relation: String)

class RegistrationActivity : ComponentActivity() {
    private lateinit var profileManager: ProfileManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileManager = ProfileManager(this)
        
        val isForce = intent.getBooleanExtra("force_registration", false)
        if (profileManager.isRegistered() && !isForce) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        setContent {
            GuardianAITheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFFF8F9FA)
                ) {
                    var currentStep by remember { mutableStateOf(if (isForce) 1 else 0) }
                    val initialProfile = if (isForce) profileManager.getProfile() else null

                    when (currentStep) {
                        0 -> WelcomeScreen(onGetStarted = { currentStep = 1 })
                        1 -> RegistrationFlow(
                            initialProfile = initialProfile,
                            onComplete = { profile ->
                                profileManager.saveProfile(profile)
                                startActivity(Intent(this, MainActivity::class.java))
                                finish()
                            },
                            onBack = { if (isForce) finish() else currentStep = 0 }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RegistrationFlow(
    initialProfile: UserProfile?,
    onComplete: (UserProfile) -> Unit,
    onBack: () -> Unit
) {
    var step by remember { mutableStateOf(1) }
    
    // Combined State
    var licenseName by remember { mutableStateOf(initialProfile?.name ?: "") }
    var licenseNumber by remember { mutableStateOf(initialProfile?.licenseNumber ?: "") }
    var dob by remember { mutableStateOf(initialProfile?.dob ?: "") }
    var issueDate by remember { mutableStateOf(initialProfile?.issueDate ?: "") }
    var validity by remember { mutableStateOf(initialProfile?.validity ?: "") }
    var bloodGroup by remember { mutableStateOf(initialProfile?.bloodGroup ?: "") }
    var address by remember { mutableStateOf(initialProfile?.address ?: "") }
    var organDonor by remember { mutableStateOf(initialProfile?.organDonor ?: "") }
    var contacts by remember { mutableStateOf(initialProfile?.contacts ?: listOf<EmergencyContact>()) }
    
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    
    Column(modifier = Modifier.fillMaxSize()) {
        // Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { if (step > 1) step-- else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }

        // Progress Bar (Step 1 of 6 style)
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Step $step of 6",
                    fontSize = 14.sp,
                    color = Color.Gray,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${(step * 100 / 6)}%",
                    fontSize = 14.sp,
                    color = Color(0xFF2962FF),
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { step.toFloat() / 6f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = Color(0xFF2962FF),
                trackColor = Color.LightGray.copy(alpha = 0.3f)
            )
            Spacer(modifier = Modifier.height(20.dp))
            // Step Circles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                (1..6).forEach { i ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (i == step) Color(0xFF2962FF) else if (i < step) Color(0xFF2962FF).copy(alpha = 0.2f) else Color.LightGray.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = i.toString(),
                            color = if (i == step) Color.White else Color.Gray,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(40.dp))

        // Step Content
        when (step) {
            1 -> ScanLicenseStep(
                onImageProcessed = { bitmap, text ->
                    capturedBitmap = bitmap
                    processLicenseText(text) { name, num, d, id, v, bg, addr, od ->
                        licenseName = name; licenseNumber = num; dob = d; issueDate = id
                        validity = v; bloodGroup = bg; address = addr; organDonor = od
                    }
                    step = 2
                }
            )
            else -> {
                // Fallback to the full form for now while we build other steps
                RegistrationScreen(
                    initialProfile = UserProfile(
                        licenseName, licenseNumber, dob, bloodGroup, issueDate, validity, address, organDonor, contacts
                    ),
                    onRegistrationComplete = onComplete
                )
            }
        }
    }
}

@Composable
fun ScanLicenseStep(onImageProcessed: (Bitmap, String) -> Unit) {
    val context = LocalContext.current
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val inputStream = context.contentResolver.openInputStream(it)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            if (bitmap != null) {
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(inputImage)
                    .addOnSuccessListener { visionText ->
                        onImageProcessed(bitmap, visionText.text)
                    }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Text(
            text = "Scan Driving License",
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.Black
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Place your driving license inside the frame for instant verification.",
            fontSize = 16.sp,
            color = Color.Gray,
            lineHeight = 24.sp
        )

        Spacer(modifier = Modifier.height(40.dp))

        // Professional Camera Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xFF0D1117))
        ) {
            CameraScanner(
                onImageCaptured = onImageProcessed,
                onGalleryClick = { galleryLauncher.launch("image/*") }
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Improved Tip Box
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFFE3F2FD),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FlashOn,
                        contentDescription = null,
                        tint = Color(0xFF2962FF),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = "Ensure good lighting and place the license inside the frame.",
                    fontSize = 14.sp,
                    color = Color(0xFF1565C0),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF2979FF), Color(0xFF2962FF))
                    ),
                    shape = RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.size(80.dp),
                    color = Color.White.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Guardian",
                    color = Color.White,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "The smarter safety companion\nfor every vehicle.",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 24.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FeatureCard(
                icon = Icons.Default.Security,
                title = "AI Protection",
                desc = "Smart vehicle identity",
                modifier = Modifier.weight(1f)
            )
            FeatureCard(
                icon = Icons.Default.NotificationsActive,
                title = "Instant Alerts",
                desc = "Emergency notifications",
                modifier = Modifier.weight(1f)
            )
            FeatureCard(
                icon = Icons.Default.MedicalServices,
                title = "Medical Passport",
                desc = "First responder ready",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onGetStarted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2962FF))
            ) {
                Text("Get Started", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { /* Learn More */ },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, Color(0xFF2962FF)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2962FF))
            ) {
                Text("Learn More", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "Already have an account? Log in",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = Color.Gray,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun FeatureCard(icon: ImageVector, title: String, desc: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.height(130.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8F9FA)),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                title, 
                fontWeight = FontWeight.Bold, 
                fontSize = 13.sp, 
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
            Text(
                desc, 
                fontSize = 11.sp, 
                color = Color.Gray, 
                textAlign = TextAlign.Center,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
fun RegistrationScreen(initialProfile: UserProfile?, onRegistrationComplete: (UserProfile) -> Unit) {
    var licenseName by remember { mutableStateOf(initialProfile?.name ?: "") }
    var licenseNumber by remember { mutableStateOf(initialProfile?.licenseNumber ?: "") }
    var dob by remember { mutableStateOf(initialProfile?.dob ?: "") }
    var issueDate by remember { mutableStateOf(initialProfile?.issueDate ?: "") }
    var validity by remember { mutableStateOf(initialProfile?.validity ?: "") }
    var bloodGroup by remember { mutableStateOf(initialProfile?.bloodGroup ?: "") }
    var address by remember { mutableStateOf(initialProfile?.address ?: "") }
    var organDonor by remember { mutableStateOf(initialProfile?.organDonor ?: "") }
    
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var contacts by remember { mutableStateOf(initialProfile?.contacts ?: listOf<EmergencyContact>()) }
    var isProcessing by remember { mutableStateOf(false) }

    // Date Picker State
    var showDatePicker by remember { mutableStateOf(false) }
    var datePickerType by remember { mutableStateOf("") } 
    val datePickerState = rememberDatePickerState()
    
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
                        val formattedDate = sdf.format(Date(millis))
                        when (datePickerType) {
                            "DOB" -> dob = formattedDate
                            "ISSUE" -> issueDate = formattedDate
                            "VALIDITY" -> validity = formattedDate
                        }
                    }
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val uris = mutableListOf<Uri>()
            
            data?.data?.let { uris.add(it) }
            data?.clipData?.let { clipData ->
                for (i in 0 until clipData.itemCount) {
                    uris.add(clipData.getItemAt(i).uri)
                }
            }

            val newContacts = mutableListOf<EmergencyContact>()
            uris.forEach { uri ->
                val projection = arrayOf(
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                    val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    
                    if (cursor.moveToFirst()) {
                        val name = if (nameIdx != -1) cursor.getString(nameIdx) ?: "Unknown" else "Unknown"
                        val number = if (numberIdx != -1) cursor.getString(numberIdx) ?: "" else ""
                        if (number.isNotBlank()) {
                            newContacts.add(EmergencyContact(name, number, "Contact"))
                        }
                    }
                }
            }

            val combined = contacts + newContacts
            val uniqueContacts = combined.distinctBy { it.phone }
            contacts = uniqueContacts.take(5)
            
            if (uniqueContacts.size > 5) {
                Toast.makeText(context, "Maximum 5 contacts allowed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(contacts.size) {
        if (contacts.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .verticalScroll(scrollState)
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text("Verify Extracted Data", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))
        
        val customTextStyle = TextStyle(
            color = Color(0xFF3F51B5), 
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )

        val isFormValid = licenseName.isNotBlank() && 
                         licenseNumber.isNotBlank() && 
                         dob.isNotBlank() && 
                         issueDate.isNotBlank() && 
                         validity.isNotBlank() && 
                         bloodGroup.isNotBlank() && 
                         address.isNotBlank() && 
                         organDonor.isNotBlank() && 
                         contacts.size >= 2

        RegistrationTextField("Name", licenseName, { licenseName = it }, customTextStyle)
        RegistrationTextField("License Number", licenseNumber, { licenseNumber = it }, customTextStyle)
        
        Row(modifier = Modifier.fillMaxWidth()) {
            RegistrationDateField("DOB", dob, { 
                datePickerType = "DOB"
                showDatePicker = true 
            }, customTextStyle, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            RegistrationTextField("Blood Group", bloodGroup, { bloodGroup = it }, customTextStyle, Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            RegistrationDateField("Issue Date", issueDate, { 
                datePickerType = "ISSUE"
                showDatePicker = true 
            }, customTextStyle, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            RegistrationDateField("Valid Till", validity, { 
                datePickerType = "VALIDITY"
                showDatePicker = true 
            }, customTextStyle, Modifier.weight(1f))
        }

        RegistrationTextField("Address", address, { address = it }, customTextStyle)
        RegistrationTextField("Organ Donor Status", organDonor, { organDonor = it }, customTextStyle)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF5F5F5), RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Emergency Contacts", style = MaterialTheme.typography.titleLarge, color = Color(0xFF1A237E))
                    Text(
                        text = "Min 2, Max 5 required (${contacts.size} added)",
                        fontSize = 12.sp,
                        color = if (contacts.size < 2) Color.Red else Color.Gray
                    )
                }
                IconButton(
                    onClick = {
                        if (contacts.size >= 5) {
                            Toast.makeText(context, "Max 5 contacts reached", Toast.LENGTH_SHORT).show()
                        } else {
                            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI).apply {
                                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            }
                            contactPickerLauncher.launch(intent)
                        }
                    },
                    colors = IconButtonDefaults.iconButtonColors(containerColor = Color(0xFF3F51B5), contentColor = Color.White)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Contact")
                }
            }
            
            if (contacts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                contacts.forEach { contact ->
                    ListItem(
                        headlineContent = { Text(contact.name, fontWeight = FontWeight.Bold) },
                        supportingContent = { Text(contact.phone) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        trailingContent = {
                            IconButton(onClick = { contacts = contacts.filter { it != contact } }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Remove", tint = Color.LightGray)
                            }
                        }
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Button(
            onClick = {
                val profile = UserProfile(
                    name = licenseName,
                    licenseNumber = licenseNumber,
                    dob = dob,
                    bloodGroup = bloodGroup,
                    issueDate = issueDate,
                    validity = validity,
                    address = address,
                    organDonor = organDonor,
                    contacts = contacts
                )
                onRegistrationComplete(profile)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            enabled = isFormValid,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF1A237E),
                disabledContainerColor = Color.LightGray
            )
        ) {
            Text(
                text = "FINISH REGISTRATION",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }
        
        if (!isFormValid && (licenseName.isNotBlank() || contacts.isNotEmpty())) {
            Text(
                text = "Please fill all fields and add at least 2 contacts",
                color = Color.Red,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally)
            )
        }

        Spacer(modifier = Modifier.height(48.dp))
    }
}

fun processLicenseText(
    scannedText: String, 
    onResult: (name: String, num: String, dob: String, id: String, v: String, bg: String, addr: String, od: String) -> Unit
) {
    val fullText = scannedText.uppercase()
    val lines = scannedText.lines().map { it.trim() }.filter { it.isNotBlank() }
    
    var name = ""; var num = ""; var dob = ""; var id = ""; var v = ""; var bg = ""; var addr = ""; var od = "NO"

    if (lines.isNotEmpty()) {
        val nameLabelIndex = lines.indexOfFirst { it.uppercase().contains("NAME") }
        if (nameLabelIndex != -1) {
            val line = lines[nameLabelIndex]
            val potentialName = if (line.contains(":")) line.substringAfter(":").trim() else ""
            if (potentialName.length > 3 && !potentialName.any { it.isDigit() }) {
                name = potentialName
            } else if (nameLabelIndex + 1 < lines.size) {
                val nextLine = lines[nameLabelIndex + 1]
                if (!nextLine.any { it.isDigit() } && !nextLine.uppercase().contains("DATE")) {
                    name = nextLine
                }
            }
        }
        
        if (name.isBlank() || name.uppercase().contains("DRIVING")) {
            name = lines.find { line ->
                val up = line.uppercase()
                line.length > 5 && !line.any { it.isDigit() } && !up.contains("INDIA") && !up.contains("LICEN") && !up.contains("UNION") && !up.contains("DRIVING") && !up.contains("STATE") && !up.contains("GOVERNMENT") && !up.contains("TRANSPORT") && !up.contains("DATE")
            } ?: ""
        }
        
        val licensePattern = Pattern.compile("[A-Z]{2}[0-9]{2}[\\s-]?[0-9]{11}|[A-Z]{2}-[0-9]{13}")
        val matcher = licensePattern.matcher(fullText)
        if (matcher.find()) {
            num = matcher.group()
        } else {
            num = lines.find { it.any { c -> c.isDigit() } && it.length > 10 } ?: ""
        }

        val datePattern = Pattern.compile("(0[1-9]|[12][0-9]|3[01])[-/.](0[1-9]|1[012])[-/.](19|20)\\d\\d")
        val allDates = mutableListOf<String>()
        val dateMatcher = datePattern.matcher(fullText)
        while (dateMatcher.find()) {
            allDates.add(dateMatcher.group())
        }

        if (allDates.isNotEmpty()) {
            val sortedDates = allDates.distinct().sortedBy { dateStr ->
                try {
                    SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).parse(dateStr.replace("/", "-").replace(".", "-"))?.time ?: 0L
                } catch (e: Exception) { 0L }
            }
            if (sortedDates.size >= 1) dob = sortedDates[0]
            if (sortedDates.size >= 2) v = sortedDates.last()
            if (sortedDates.size >= 3) id = sortedDates[1]
            
            lines.forEach { line ->
                val up = line.uppercase()
                val m = datePattern.matcher(line)
                if (m.find()) {
                    val d = m.group()
                    if (up.contains("DOB") || up.contains("BIRTH")) dob = d
                    if (up.contains("ISSUE") || up.contains("DOI")) id = d
                    if (up.contains("VALID") || up.contains("EXP")) v = d
                }
            }
        }

        val bgPattern = Pattern.compile("(A|B|AB|O)[\\s]*[+-]")
        val bgMatcher = bgPattern.matcher(fullText)
        if (bgMatcher.find()) bg = bgMatcher.group()

        if (fullText.contains("DONOR: Y") || fullText.contains("DONOR:Y") || fullText.endsWith(" Y")) {
            od = "YES"
        }

        val addrIndex = lines.indexOfFirst { it.uppercase().contains("ADD") }
        if (addrIndex != -1) {
            val addrLines = mutableListOf<String>()
            val startLine = lines[addrIndex]
            val afterLabel = startLine.substringAfter(":").substringAfter("ADD").substringAfter("Address").trim()
            if (afterLabel.length > 2) addrLines.add(afterLabel)

            for (i in (addrIndex + 1)..(addrIndex + 5).coerceAtMost(lines.size - 1)) {
                val l = lines[i]
                val upL = l.uppercase()
                if (upL.contains("ISSUE") || upL.contains("VALID") || upL.contains("DONOR") || upL.contains("PHONE") || l.contains("-20")) break
                if (l.length > 3) addrLines.add(l)
            }
            addr = addrLines.joinToString(" ").replace(Regex("(?i)ORGAN DONOR:?\\s*[YN]?"), "").trim()
        }
    }
    onResult(name, num, dob, id, v, bg, addr, od)
}

@Composable
fun RegistrationDateField(
    label: String,
    value: String,
    onClick: () -> Unit,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = { },
            label = { Text(label) },
            textStyle = textStyle,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            readOnly = true,
            enabled = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedLabelColor = MaterialTheme.colorScheme.primary
            )
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = 4.dp)
                .clickable { onClick() }
        )
    }
}

@Composable
fun RegistrationTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        textStyle = textStyle,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedLabelColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
fun CameraScanner(onImageCaptured: (Bitmap, String) -> Unit, onGalleryClick: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    
    val previewView = remember { PreviewView(context) }
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    val imageCapture = remember { ImageCapture.Builder().build() }
    
    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView({ previewView }, modifier = Modifier.fillMaxSize())
        
        // Guided Overlay with Dashed Frame
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val boxWidth = canvasWidth * 0.85f
            val boxHeight = boxWidth * 0.63f
            
            val left = (canvasWidth - boxWidth) / 2
            val top = (canvasHeight - boxHeight) / 2
            
            val rect = Rect(Offset(left, top), Size(boxWidth, boxHeight))
            
            // Dim background
            drawRect(color = Color.Black.copy(alpha = 0.5f), size = size)
            
            // Clear center
            drawRoundRect(
                color = Color.Transparent,
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = CornerRadius(20.dp.toPx()),
                blendMode = BlendMode.Clear
            )
            
            // Dashed Border
            drawRoundRect(
                color = Color.White.copy(alpha = 0.5f),
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = CornerRadius(20.dp.toPx()),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                )
            )

            // Blue Corners
            val cornerLength = 40.dp.toPx()
            val strokeWidth = 4.dp.toPx()
            val blue = Color(0xFF2962FF)
            
            // Top Left
            drawLine(blue, Offset(left, top + cornerLength), Offset(left, top), strokeWidth, StrokeCap.Round)
            drawLine(blue, Offset(left, top), Offset(left + cornerLength, top), strokeWidth, StrokeCap.Round)
            
            // Top Right
            drawLine(blue, Offset(left + boxWidth - cornerLength, top), Offset(left + boxWidth, top), strokeWidth, StrokeCap.Round)
            drawLine(blue, Offset(left + boxWidth, top), Offset(left + boxWidth, top + cornerLength), strokeWidth, StrokeCap.Round)
            
            // Bottom Left
            drawLine(blue, Offset(left, top + boxHeight - cornerLength), Offset(left, top + boxHeight), strokeWidth, StrokeCap.Round)
            drawLine(blue, Offset(left, top + boxHeight), Offset(left + cornerLength, top + boxHeight), strokeWidth, StrokeCap.Round)
            
            // Bottom Right
            drawLine(blue, Offset(left + boxWidth - cornerLength, top + boxHeight), Offset(left + boxWidth, top + boxHeight), strokeWidth, StrokeCap.Round)
            drawLine(blue, Offset(left + boxWidth, top + boxHeight - cornerLength), Offset(left + boxWidth, top + boxHeight), strokeWidth, StrokeCap.Round)
        }

        Text(
            text = "Align license here",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // Bottom Controls
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gallery Button
            IconButton(
                onClick = onGalleryClick,
                modifier = Modifier
                    .size(56.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
            ) {
                Icon(Icons.Default.Upload, contentDescription = "Upload", tint = Color.White)
            }
            
            // Shutter Button
            Surface(
                modifier = Modifier
                    .size(84.dp)
                    .clickable {
                        imageCapture.takePicture(
                            cameraExecutor,
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bitmap = imageProxyToBitmap(image)
                                    if (bitmap != null) {
                                        val inputImage = InputImage.fromBitmap(bitmap, 0)
                                        textRecognizer.process(inputImage)
                                            .addOnSuccessListener { visionText ->
                                                onImageCaptured(bitmap, visionText.text)
                                            }
                                    }
                                    image.close()
                                }
                                override fun onError(exception: ImageCaptureException) { }
                            }
                        )
                    },
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(6.dp, Color.White.copy(alpha = 0.3f))
            ) { }

            // Flip Button
            IconButton(
                onClick = { /* Switch Camera */ },
                modifier = Modifier
                    .size(56.dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
            ) {
                Icon(Icons.Default.FlipCameraIos, contentDescription = "Flip", tint = Color.White)
            }
        }

        LaunchedEffect(Unit) {
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                } catch (e: Exception) { }
            }, ContextCompat.getMainExecutor(context))
        }
    }
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    val planeProxy = image.planes[0]
    val buffer: ByteBuffer = planeProxy.buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    val matrix = Matrix()
    matrix.postRotate(image.imageInfo.rotationDegrees.toFloat())
    return bitmap?.let {
        Bitmap.createBitmap(it, 0, 0, it.width, it.height, matrix, true)
    }
}
