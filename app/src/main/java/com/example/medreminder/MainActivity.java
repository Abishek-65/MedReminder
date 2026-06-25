package com.example.medreminder;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private LinearLayout medicationContainer;
    private Button btnAddMed, btnEmergencyCall, btnAddContact;
    private static final int REQUEST_CALL_PERMISSION = 102;
    private static final String PREFS_NAME = "MedReminderPrefs";
    private static final String KEY_SAVED_MEDS = "saved_meds";
    private static final String KEY_CONTACTS = "saved_contacts";

    private ArrayList<String> contactNames = new ArrayList<>();
    private ArrayList<String> contactNumbers = new ArrayList<>();
    private String pendingCallNumber = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        medicationContainer = findViewById(R.id.medicationContainer);
        btnAddMed = findViewById(R.id.btnAddMed);
        btnEmergencyCall = findViewById(R.id.btnEmergencyCall);
        btnAddContact = findViewById(R.id.btnAddContact);

        // Request Notifications
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }

        loadMedicinesFromStorage();
        loadEmergencyContacts();

        btnAddMed.setOnClickListener(v -> addNewMedicineRow(null, null, null));
        btnEmergencyCall.setOnClickListener(v -> showChooseContactDialog());
        btnAddContact.setOnClickListener(v -> showAddContactDialog());
    }

    // --- CONTACT LOGIC ---
    private void loadEmergencyContacts() {
        contactNames.clear();
        contactNumbers.clear();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String savedContacts = prefs.getString(KEY_CONTACTS, "Ambulance,108;");
        if (!savedContacts.isEmpty()) {
            String[] contacts = savedContacts.split(";");
            for (String c : contacts) {
                if (c.contains(",")) {
                    String[] parts = c.split(",");
                    contactNames.add(parts[0]);
                    contactNumbers.add(parts[1]);
                }
            }
        }
    }

    private void saveEmergencyContacts() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < contactNames.size(); i++) {
            sb.append(contactNames.get(i)).append(",").append(contactNumbers.get(i)).append(";");
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putString(KEY_CONTACTS, sb.toString()).apply();
    }

    private void showChooseContactDialog() {
        if (contactNames.isEmpty()) {
            Toast.makeText(this, "No contacts found.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] displayArray = new String[contactNames.size()];
        for (int i = 0; i < contactNames.size(); i++) {
            displayArray[i] = contactNames.get(i) + " (" + contactNumbers.get(i) + ")";
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Select Contact to Call");
        builder.setItems(displayArray, (dialog, which) -> {
            pendingCallNumber = contactNumbers.get(which);
            makeEmergencyCall();
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private void showAddContactDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Add New Emergency Contact");

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 20, 50, 20);

        final EditText nameInput = new EditText(this);
        nameInput.setHint("Contact Name");
        layout.addView(nameInput);

        final EditText numberInput = new EditText(this);
        numberInput.setHint("Phone Number");
        numberInput.setInputType(InputType.TYPE_CLASS_PHONE);
        layout.addView(numberInput);

        builder.setView(layout);

        builder.setPositiveButton("Add", (dialog, which) -> {
            String newName = nameInput.getText().toString().trim().replace(",", "").replace(";", "");
            String newNumber = numberInput.getText().toString().trim().replace(",", "").replace(";", "");

            if (!newName.isEmpty() && !newNumber.isEmpty()) {
                contactNames.add(newName);
                contactNumbers.add(newNumber);
                saveEmergencyContacts();
                Toast.makeText(this, "Added!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Fields cannot be empty", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNeutralButton("Clear All", (dialog, which) -> {
            contactNames.clear();
            contactNumbers.clear();
            saveEmergencyContacts();
            Toast.makeText(this, "Contacts cleared.", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    // --- MEDICINE / ALARM LOGIC ---
    private void loadMedicinesFromStorage() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String savedData = prefs.getString(KEY_SAVED_MEDS, "");

        if (savedData.isEmpty()) {
            addNewMedicineRow(null, null, null);
            return;
        }

        String[] rows = savedData.split(";");
        for (String row : rows) {
            if (row.isEmpty()) continue;
            String[] parts = row.split(",");
            if (parts.length == 4) {
                int id = Integer.parseInt(parts[0]);
                String name = parts[1];
                int[] time = {Integer.parseInt(parts[2]), Integer.parseInt(parts[3])};
                addNewMedicineRow(id, name, time);
            }
        }
    }

    private void saveMedicinesToStorage() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        StringBuilder dataString = new StringBuilder();

        for (int i = 0; i < medicationContainer.getChildCount(); i++) {
            View rowView = medicationContainer.getChildAt(i);
            EditText etMedName = rowView.findViewById(R.id.etMedName);

            if (!etMedName.isEnabled()) {
                String name = etMedName.getText().toString().trim().replace(";", "").replace(",", "");
                int[] time = (int[]) rowView.getTag();
                int id = rowView.getId();

                if (time != null && !name.isEmpty()) {
                    dataString.append(id).append(",")
                            .append(name).append(",")
                            .append(time[0]).append(",")
                            .append(time[1]).append(";");
                }
            }
        }
        prefs.edit().putString(KEY_SAVED_MEDS, dataString.toString()).apply();
    }

    private void addNewMedicineRow(Integer existingId, String existingName, int[] existingTime) {
        View rowView = getLayoutInflater().inflate(R.layout.row_medicine, null);

        EditText etMedName = rowView.findViewById(R.id.etMedName);
        Button btnPickTime = rowView.findViewById(R.id.btnPickTime);
        ImageButton btnEditSave = rowView.findViewById(R.id.btnEditSave);
        ImageButton btnRemoveRow = rowView.findViewById(R.id.btnRemoveRow);

        int requestCode = (existingId != null) ? existingId : View.generateViewId();
        rowView.setId(requestCode);

        if (existingName != null && existingTime != null) {
            etMedName.setText(existingName);
            rowView.setTag(existingTime);
            btnPickTime.setText(String.format(Locale.getDefault(), "%02d:%02d", existingTime[0], existingTime[1]));
            etMedName.setEnabled(false);
            btnPickTime.setEnabled(false);
            btnEditSave.setImageResource(android.R.drawable.ic_menu_edit);
        }

        btnPickTime.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            int defaultHour = (rowView.getTag() != null) ? ((int[]) rowView.getTag())[0] : c.get(Calendar.HOUR_OF_DAY);
            int defaultMinute = (rowView.getTag() != null) ? ((int[]) rowView.getTag())[1] : c.get(Calendar.MINUTE);

            TimePickerDialog timePickerDialog = new TimePickerDialog(this,
                    (view, hourOfDay, minute) -> {
                        int[] selectedTime = {hourOfDay, minute};
                        rowView.setTag(selectedTime);
                        btnPickTime.setText(String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute));
                    }, defaultHour, defaultMinute, false);
            timePickerDialog.show();
        });

        btnEditSave.setOnClickListener(v -> {
            if (etMedName.isEnabled()) {
                String medName = etMedName.getText().toString().trim();
                int[] selectedTime = (int[]) rowView.getTag();

                if (medName.isEmpty() || selectedTime == null) {
                    Toast.makeText(this, "Please enter a name and pick a time", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (scheduleSingleAlarm(selectedTime[0], selectedTime[1], medName, requestCode)) {
                    etMedName.setEnabled(false);
                    btnPickTime.setEnabled(false);
                    btnEditSave.setImageResource(android.R.drawable.ic_menu_edit);
                    saveMedicinesToStorage();
                    Toast.makeText(this, "Reminder scheduled", Toast.LENGTH_SHORT).show();
                }
            } else {
                etMedName.setEnabled(true);
                btnPickTime.setEnabled(true);
                btnEditSave.setImageResource(android.R.drawable.ic_menu_save);
            }
        });

        btnRemoveRow.setOnClickListener(v -> {
            cancelSingleAlarm(requestCode);
            medicationContainer.removeView(rowView);
            saveMedicinesToStorage();
            if (medicationContainer.getChildCount() == 0) {
                addNewMedicineRow(null, null, null);
            }
        });

        medicationContainer.addView(rowView);
    }

    private boolean scheduleSingleAlarm(int hour, int minute, String medName, int requestCode) {
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);

        // ALARM FIX 1: Open settings automatically if Exact Alarm permission is missing on Android 12+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                Toast.makeText(this, "Please grant Exact Alarm permission to use reminders.", Toast.LENGTH_LONG).show();
                Intent intent = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
                return false;
            }
        }

        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);       // ALARM FIX 2: Clear seconds
        calendar.set(Calendar.MILLISECOND, 0);  // ALARM FIX 3: Clear milliseconds!

        if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }

        Intent intent = new Intent(this, ReminderReceiver.class);
        intent.putExtra("medicineName", medName);

        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (alarmManager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.getTimeInMillis(), pendingIntent);
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, calendar.getTimeInMillis(), pendingIntent);
            }
        }
        return true;
    }

    private void cancelSingleAlarm(int requestCode) {
        Intent intent = new Intent(this, ReminderReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(this, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }
    }

    private void makeEmergencyCall() {
        if (pendingCallNumber.isEmpty()) return;

        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{android.Manifest.permission.CALL_PHONE}, REQUEST_CALL_PERMISSION);
        } else {
            Intent callIntent = new Intent(Intent.ACTION_CALL);
            callIntent.setData(Uri.parse("tel:" + pendingCallNumber));
            startActivity(callIntent);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CALL_PERMISSION && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            makeEmergencyCall();
        }
    }
}