package br.com.mihontokindle;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_FOLDER = 41;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<Chapter> chapters = new ArrayList<>();
    private SharedPreferences preferences;
    private Uri folderUri;
    private EditText kindleEmail;
    private TextView folderSummary, sectionSummary, statusText, totalText;
    private ListView chapterList;
    private ProgressBar progress;
    private Button pickButton, makeButton, selectAllButton, clearSelectionButton;
    private ChapterAdapter adapter;
    private boolean busy;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("mihon_to_kindle", MODE_PRIVATE);
        String savedFolder = preferences.getString("folder_uri", null);
        if (savedFolder != null) folderUri = Uri.parse(savedFolder);
        buildScreen();
        refreshFolderLabel();
        loadSavedEmail();
        if (folderUri != null) scanFolder();
    }

    private void buildScreen() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(16));
        page.setBackgroundColor(getColor(R.color.paper));

        TextView eyebrow = text("MIHON  ·  KINDLE", 10, R.color.plum, true);
        eyebrow.setLetterSpacing(0.08f);
        page.addView(eyebrow);

        TextView title = text("Seus capítulos,\nprontos para ler.", 28, R.color.ink, true);
        title.setPadding(0, dp(8), 0, dp(4));
        page.addView(title);

        TextView intro = text("Escolha os downloads do Mihon, monte EPUBs e envie para a biblioteca Kindle.",
                13, R.color.muted, false);
        intro.setLineSpacing(dp(4), 1f);
        page.addView(intro);

        LinearLayout folderCard = card();
        folderCard.addView(text("Pasta do Mihon", 12, R.color.ink, true));
        folderSummary = text("Nenhuma pasta escolhida", 14, R.color.ink, true);
        folderSummary.setPadding(0, dp(8), 0, dp(12));
        folderCard.addView(folderSummary);
        pickButton = button("Escolher pasta", false);
        folderCard.addView(pickButton);
        pickButton.setOnClickListener(v -> chooseFolder());
        page.addView(folderCard, marginParams(-1, -2, 0, dp(20), 0, 0));

        LinearLayout emailCard = card();
        emailCard.addView(text("E-mail pessoal do Kindle", 12, R.color.ink, true));
        kindleEmail = new EditText(this);
        kindleEmail.setSingleLine(true);
        kindleEmail.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        kindleEmail.setHint("nome_123@kindle.com");
        kindleEmail.setTextSize(12);
        kindleEmail.setTextColor(getColor(R.color.ink));
        kindleEmail.setPadding(dp(14), 0, dp(14), 0);
        kindleEmail.setBackground(roundedBackground(R.color.card, R.color.line, 8));
        emailCard.addView(kindleEmail, marginParams(-1, dp(40), 0, dp(8), 0, 0));

        TextView emailHint = text("Use o endereço pessoal exibido nas configurações do Kindle.",
                11, R.color.muted, false);
        emailHint.setPadding(0, dp(3), 0, dp(8));
        emailCard.addView(emailHint);
        Button saveEmail = button("Salvar endereço", false);
        emailCard.addView(saveEmail);
        saveEmail.setOnClickListener(v -> saveEmail());
        page.addView(emailCard, marginParams(-1, -2, 0, dp(12), 0, 0));

        LinearLayout listHeading = new LinearLayout(this);
        listHeading.setGravity(Gravity.CENTER_VERTICAL);
        listHeading.setPadding(0, dp(20), 0, dp(8));
        TextView chaptersTitle = text("Capítulos encontrados", 16, R.color.ink, true);
        listHeading.addView(chaptersTitle, new LinearLayout.LayoutParams(-2, -2));
        totalText = text("0", 11, R.color.plum, true);
        totalText.setGravity(Gravity.CENTER);
        totalText.setPadding(dp(10), dp(3), dp(10), dp(3));
        totalText.setBackground(roundedBackground(R.color.soft_plum, R.color.soft_plum, 999));
        listHeading.addView(totalText, marginParams(-2, -2, dp(8), 0, 0, 0));
        page.addView(listHeading);

        sectionSummary = text("Escolha a pasta para começar.", 11, R.color.muted, false);
        sectionSummary.setPadding(0, 0, 0, dp(10));
        page.addView(sectionSummary);

        LinearLayout batchActions = new LinearLayout(this);
        batchActions.setOrientation(LinearLayout.HORIZONTAL);
        selectAllButton = button("Selecionar todos", false);
        clearSelectionButton = button("Limpar seleção", false);
        batchActions.addView(selectAllButton, new LinearLayout.LayoutParams(0, dp(36), 1));
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(0, dp(36), 1);
        clearLp.leftMargin = dp(8);
        batchActions.addView(clearSelectionButton, clearLp);
        page.addView(batchActions, marginParams(-1, -2, 0, 0, 0, dp(8)));
        selectAllButton.setOnClickListener(v -> setAllSelected(true));
        clearSelectionButton.setOnClickListener(v -> setAllSelected(false));

        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        page.addView(progress, marginParams(-2, dp(36), 0, dp(2), 0, dp(2)));

        chapterList = new ListView(this);
        chapterList.setDivider(null);
        chapterList.setDividerHeight(dp(8));
        chapterList.setCacheColorHint(android.graphics.Color.TRANSPARENT);
        adapter = new ChapterAdapter();
        chapterList.setAdapter(adapter);
        page.addView(chapterList, new LinearLayout.LayoutParams(-1, 0, 1));

        statusText = text("", 11, R.color.muted, false);
        statusText.setPadding(0, dp(6), 0, dp(8));
        page.addView(statusText);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        makeButton = button("Criar EPUB e enviar", true);
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(-1, dp(40));
        actions.addView(makeButton, sendLp);
        makeButton.setOnClickListener(v -> createAndSend());
        page.addView(actions);
        setContentView(page);
        updateSelectionSummary();
    }

    private void chooseFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(intent, PICK_FOLDER); }
        catch (Exception e) { toast("Não consegui abrir o seletor de pastas."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_FOLDER || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        folderUri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(folderUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            preferences.edit().putString("folder_uri", folderUri.toString()).apply();
            refreshFolderLabel();
            scanFolder();
        } catch (SecurityException e) {
            folderUri = null;
            toast("O Android não concedeu acesso a essa pasta. Escolha outra pasta compartilhada.");
        }
    }

    private void refreshFolderLabel() {
        if (folderUri == null) {
            folderSummary.setText("Nenhuma pasta escolhida");
            return;
        }
        String name = folderUri.getLastPathSegment();
        if (name != null && name.contains("/")) name = name.substring(name.lastIndexOf('/') + 1);
        folderSummary.setText(name == null || name.isEmpty() ? "Pasta selecionada" : name);
    }

    private void scanFolder() {
        if (folderUri == null) {
            toast("Escolha a pasta de downloads do Mihon primeiro.");
            return;
        }
        setBusy(true, "Lendo a pasta...");
        worker.execute(() -> {
            try {
                List<Chapter> result = EpubBuilder.scan(this, folderUri);
                runOnUiThread(() -> {
                    chapters.clear();
                    chapters.addAll(result);
                    adapter.notifyDataSetChanged();
                    totalText.setText(String.valueOf(chapters.size()));
                    sectionSummary.setText(chapters.isEmpty()
                            ? "Não encontrei capítulos. Confira se escolheu a pasta Downloads do Mihon."
                            : chapters.size() + (chapters.size() == 1
                            ? " capítulo pronto para selecionar."
                            : " capítulos prontos para selecionar."));
                    statusText.setText(chapters.isEmpty()
                            ? "Aceita pastas de capítulos com imagens e arquivos CBZ."
                            : "Toque nos capítulos que quer enviar.");
                    updateSelectionSummary();
                    setBusy(false, "");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setBusy(false, "");
                    new AlertDialog.Builder(this).setTitle("Não consegui ler a pasta")
                            .setMessage("Se os downloads estiverem dentro de Android/data, o Android bloqueia o acesso a partir do app. " +
                                    "No Mihon, mude o local de armazenamento para uma pasta compartilhada, como Mihon na memória interna, e selecione essa pasta aqui.\n\nDetalhe: " +
                                    safeMessage(e))
                            .setPositiveButton("Entendi", null).show();
                });
            }
        });
    }

    private void saveEmail() {
        String value = kindleEmail.getText().toString().trim();
        if (!value.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) {
            toast("Digite um endereço Kindle válido, como nome@kindle.com.");
            return;
        }
        preferences.edit().putString("kindle_email", value).apply();
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(kindleEmail.getWindowToken(), 0);
        toast("Endereço Kindle salvo.");
    }

    private void loadSavedEmail() { kindleEmail.setText(preferences.getString("kindle_email", "")); }

    private void createAndSend() {
        String address = kindleEmail.getText().toString().trim();
        if (!address.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) {
            toast("Salve um endereço Kindle válido antes de enviar.");
            return;
        }
        List<Chapter> chosen = new ArrayList<>();
        for (Chapter chapter : chapters) if (chapter.selected) chosen.add(chapter);
        if (chosen.isEmpty()) { toast("Selecione pelo menos um capítulo."); return; }
        preferences.edit().putString("kindle_email", address).apply();
        setBusy(true, "Preparando " + chosen.size() + (chosen.size() == 1 ? " EPUB." : " EPUBs."));
        worker.execute(() -> {
            List<Uri> attachments = new ArrayList<>();
            String error = null;
            try {
                for (Chapter chapter : chosen) {
                    EpubBuilder.loadPages(this, chapter);
                    String filename = EpubBuilder.safeFilename(chapter.series + " - " + chapter.title) + ".epub";
                    android.content.ContentValues values = new android.content.ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "application/epub+zip");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Mihon to Kindle");
                    Uri outputUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (outputUri == null) throw new IllegalStateException("Não consegui criar o arquivo EPUB.");
                    try (OutputStream out = getContentResolver().openOutputStream(outputUri)) {
                        if (out == null) throw new IllegalStateException("Não consegui gravar o EPUB.");
                        writeChapter(out, chapter);
                    } catch (Exception exportFailure) {
                        getContentResolver().delete(outputUri, null, null);
                        throw exportFailure;
                    } finally {
                        chapter.pages.clear();
                    }
                    attachments.add(outputUri);
                }
            } catch (Exception e) { error = safeMessage(e); }
            final String finalError = error;
            runOnUiThread(() -> {
                setBusy(false, "");
                if (finalError != null) {
                    new AlertDialog.Builder(this).setTitle("Falha ao criar EPUB")
                            .setMessage(finalError + "\n\nArquivos criados antes da falha ficam em Downloads/Mihon to Kindle.")
                            .setPositiveButton("OK", null).show();
                } else launchEmail(address, attachments);
            });
        });
    }

    private void writeChapter(OutputStream output, Chapter chapter) throws Exception {
        Class<?> converter;
        try {
            converter = Class.forName("br.com.mihontokindle.KccPreview");
        } catch (ClassNotFoundException e) {
            EpubBuilder.writeEpub(output, chapter.series, chapter.title, chapter.pages);
            return;
        }
        try {
            converter.getMethod("write", android.content.Context.class, Chapter.class, OutputStream.class)
                    .invoke(null, this, chapter, output);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof Exception error) throw error;
            throw e;
        }
    }

    private void launchEmail(String address, List<Uri> attachments) {
        if (attachments.isEmpty()) return;
        Intent send = new Intent(attachments.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        send.setType("application/epub+zip");
        send.putExtra(Intent.EXTRA_EMAIL, new String[]{address});
        send.putExtra(Intent.EXTRA_SUBJECT, attachments.size() == 1 ? "Manga para Kindle" : "Mangas para Kindle");
        send.putExtra(Intent.EXTRA_TEXT, "Enviado pelo Mihon to Kindle.");
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ClipData clip = ClipData.newUri(getContentResolver(), "EPUB para Kindle", attachments.get(0));
        for (int i = 1; i < attachments.size(); i++) clip.addItem(new ClipData.Item(attachments.get(i)));
        send.setClipData(clip);
        if (attachments.size() == 1) send.putExtra(Intent.EXTRA_STREAM, attachments.get(0));
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, new ArrayList<>(attachments));
        try {
            startActivity(Intent.createChooser(send, "Enviar EPUB para o Kindle"));
            statusText.setText("Confira o anexo no app de e-mail e toque em Enviar. O remetente precisa estar autorizado no Kindle.");
        } catch (Exception e) { toast("Não encontrei um app de e-mail compatível."); }
    }

    private void setBusy(boolean busy, String message) {
        this.busy = busy;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        pickButton.setEnabled(!busy);
        makeButton.setEnabled(!busy && hasSelection());
        selectAllButton.setEnabled(!busy && !chapters.isEmpty() && !allSelected());
        clearSelectionButton.setEnabled(!busy && hasSelection());
        statusText.setText(message);
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(getColor(color));
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        return view;
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(16));
        box.setBackground(roundedBackground(R.color.card, R.color.line, 16));
        return box;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setTextColor(getColor(primary ? android.R.color.white : R.color.plum_dark));
        button.setBackground(roundedBackground(primary ? R.color.plum : R.color.card,
                primary ? R.color.plum : R.color.line, 8));
        return button;
    }

    private android.graphics.drawable.GradientDrawable roundedBackground(int fill, int stroke, int radiusDp) {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(getColor(fill));
        bg.setCornerRadius(radiusDp == 999 ? dp(999) : dp(radiusDp));
        if (fill != stroke) bg.setStroke(dp(1), getColor(stroke));
        return bg;
    }

    private LinearLayout.LayoutParams marginParams(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(left, top, right, bottom);
        return params;
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }

    private final class ChapterAdapter extends BaseAdapter {
        @Override public int getCount() { return chapters.size(); }
        @Override public Object getItem(int position) { return chapters.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            CheckBox row = recycled instanceof CheckBox ? (CheckBox) recycled : new CheckBox(MainActivity.this);
            Chapter chapter = chapters.get(position);
            row.setText(chapter.series.isEmpty() ? chapter.title : chapter.series + "\n" + chapter.title);
            row.setTextColor(getColor(R.color.ink));
            row.setTextSize(13);
            row.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            row.setButtonTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.plum)));
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setMinHeight(dp(60));
            row.setBackground(roundedBackground(chapter.selected ? R.color.soft_plum : R.color.card, R.color.line, 8));
            row.setOnCheckedChangeListener(null);
            row.setChecked(chapter.selected);
            row.setOnCheckedChangeListener((button, checked) -> {
                chapter.selected = checked;
                updateSelectionSummary();
            });
            return row;
        }
    }

    private void updateSelectionSummary() {
        int selected = 0;
        for (Chapter chapter : chapters) if (chapter.selected) selected++;
        sectionSummary.setText(chapters.isEmpty() ? "Escolha a pasta para começar." :
                selected + " de " + chapters.size() + " selecionados.");
        if (totalText != null) totalText.setText(String.valueOf(chapters.size()));
        if (selectAllButton != null) selectAllButton.setEnabled(!busy && !chapters.isEmpty() && selected < chapters.size());
        if (clearSelectionButton != null) clearSelectionButton.setEnabled(!busy && selected > 0);
        if (makeButton != null) makeButton.setEnabled(!busy && selected > 0);
    }

    private boolean hasSelection() {
        for (Chapter chapter : chapters) if (chapter.selected) return true;
        return false;
    }

    private boolean allSelected() {
        if (chapters.isEmpty()) return false;
        for (Chapter chapter : chapters) if (!chapter.selected) return false;
        return true;
    }

    private void setAllSelected(boolean selected) {
        for (Chapter chapter : chapters) chapter.selected = selected;
        adapter.notifyDataSetChanged();
        updateSelectionSummary();
    }
}
