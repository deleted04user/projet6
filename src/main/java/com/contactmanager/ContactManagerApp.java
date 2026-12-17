package com.contactmanager;

import javafx.application.Application;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.util.function.Function;

public class ContactManagerApp extends Application {
    private static final String[] GROUPS = {"Family", "Friends", "Work", "University", "Other"};

    private final ContactDAO contactDAO = new ContactDAO();
    private final ObservableList<Contact> contacts = FXCollections.observableArrayList();
    private TableView<Contact> table;
    private TextField name;
    private TextField phone;
    private TextField email;
    private ComboBox<String> group;
    private Label formMessage;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() throws SQLException {
        Database.initialize();
    }

    @Override
    public void start(Stage stage) {
        VBox contactsPanel = createContactsPanel();
        HBox.setHgrow(contactsPanel, Priority.ALWAYS);

        HBox layout = new HBox(20, createContactForm(), contactsPanel);
        layout.getStyleClass().add("app-layout");

        Scene scene = new Scene(layout, 1100, 700);
        scene.getStylesheets().add(getClass().getResource("/styles.css").toExternalForm());

        stage.setTitle("Contact Manager");
        stage.setMinWidth(900);
        stage.setMinHeight(620);
        stage.setScene(scene);
        stage.show();
        refreshContacts("Could not load saved contacts.");
    }

    private VBox createContactForm() {
        Label title = new Label("Contact Manager");
        title.getStyleClass().add("app-title");

        name = new TextField();
        phone = new TextField();
        email = new TextField();
        group = new ComboBox<>();
        group.getItems().addAll(GROUPS);
        group.setPromptText("Select a group");

        VBox fields = new VBox(12,
                labeledField("Full name", name),
                labeledField("Phone number", phone),
                labeledField("Email (optional)", email),
                labeledField("Group", group));

        Button add = new Button("Add Contact");
        add.getStyleClass().add("primary-button");
        Button update = new Button("Update Contact");
        Button delete = new Button("Delete Contact");
        delete.getStyleClass().add("delete-button");
        Button clear = new Button("Clear Form");

        var noSelection = table.getSelectionModel().selectedItemProperty().isNull();
        add.disableProperty().bind(noSelection.not());
        update.disableProperty().bind(noSelection);
        delete.disableProperty().bind(noSelection);

        add.setOnAction(event -> saveContact(null));
        update.setOnAction(event -> saveContact(table.getSelectionModel().getSelectedItem()));
        delete.setOnAction(event -> deleteSelectedContact());
        clear.setOnAction(event -> clearForm());

        for (Button button : new Button[]{add, update, delete, clear}) {
            button.setMaxWidth(Double.MAX_VALUE);
        }

        GridPane actions = new GridPane();
        actions.setHgap(8);
        actions.setVgap(8);
        // Give both button columns the same width.
        for (int i = 0; i < 2; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(50);
            actions.getColumnConstraints().add(column);
        }
        actions.addRow(0, add, update);
        actions.addRow(1, delete, clear);
        formMessage = new Label();
        formMessage.getStyleClass().add("form-message");
        formMessage.setWrapText(true);
        formMessage.visibleProperty().bind(formMessage.textProperty().isNotEmpty());
        formMessage.managedProperty().bind(formMessage.visibleProperty());

        table.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> populateForm(selected));

        VBox panel = new VBox(24, title, fields, actions, formMessage);
        panel.getStyleClass().addAll("panel", "form-panel");
        panel.setPrefWidth(312);
        panel.setMinWidth(312);
        return panel;
    }

    private VBox createContactsPanel() {
        Label title = new Label("Contacts");
        title.getStyleClass().add("section-title");

        TextField search = new TextField();
        search.setPromptText("Search by name or phone number");
        search.setAccessibleText("Search contacts by name or phone number");
        search.setDisable(true);
        HBox.setHgrow(search, Priority.ALWAYS);

        ComboBox<String> groupFilter = new ComboBox<>();
        groupFilter.setAccessibleText("Filter by group");
        groupFilter.getItems().add("All Groups");
        groupFilter.getItems().addAll(GROUPS);
        groupFilter.getSelectionModel().selectFirst();
        groupFilter.setPrefWidth(144);
        groupFilter.setDisable(true);

        table = new TableView<>(contacts);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No contacts to display"));
        table.getColumns().add(column("ID", 44, 56, Contact::getId));
        table.getColumns().add(column("Full Name", 98, 155, Contact::getName));
        table.getColumns().add(column("Phone Number", 124, 138, Contact::getPhone));
        table.getColumns().add(column("Email", 94, 176, Contact::getEmail));
        table.getColumns().add(column("Group", 75, 108, Contact::getGroupName));
        VBox.setVgrow(table, Priority.ALWAYS);

        Label total = new Label();
        total.textProperty().bind(Bindings.size(contacts).asString("Total contacts: %d"));
        total.getStyleClass().add("contact-count");

        VBox panel = new VBox(16, title, new HBox(12, search, groupFilter), table, total);
        panel.getStyleClass().add("panel");
        return panel;
    }

    private void populateForm(Contact contact) {
        name.setText(contact == null ? "" : contact.getName());
        phone.setText(contact == null ? "" : contact.getPhone());
        email.setText(contact == null || contact.getEmail() == null ? "" : contact.getEmail());
        group.setValue(contact == null ? null : contact.getGroupName());
        formMessage.setText("");
    }

    private void clearForm() {
        table.getSelectionModel().clearSelection();
        populateForm(null);
        name.requestFocus();
    }

    private void saveContact(Contact selected) {
        String fullName = name.getText().strip();
        String phoneNumber = phone.getText().strip();
        String groupName = group.getValue();
        if (fullName.isEmpty() || phoneNumber.isEmpty() || groupName == null || groupName.isBlank()) {
            formMessage.setText("Enter a name and phone number, and select a group.");
            return;
        }

        String emailAddress = email.getText().strip();
        if (emailAddress.isEmpty()) {
            emailAddress = null;
        }

        try {
            if (selected == null) {
                contactDAO.addContact(new Contact(fullName, phoneNumber, emailAddress, groupName));
            } else {
                Contact updated = new Contact(selected.getId(), fullName, phoneNumber, emailAddress, groupName);
                if (!contactDAO.updateContact(updated)) {
                    handleMissingContact();
                    return;
                }
            }
        } catch (SQLException exception) {
            reportDatabaseError("Could not save the contact.", exception);
            return;
        }

        clearForm();
        refreshContacts("Contact saved, but the list could not be refreshed. Reopen the app to reload it.");
    }

    private void deleteSelectedContact() {
        Contact selected = table.getSelectionModel().getSelectedItem();
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete " + selected.getName() + " from your contacts?", ButtonType.CANCEL, ButtonType.OK);
        confirmation.initOwner(table.getScene().getWindow());
        confirmation.setTitle("Delete Contact");
        confirmation.setHeaderText(null);
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }

        try {
            if (!contactDAO.deleteContact(selected.getId())) {
                handleMissingContact();
                return;
            }
        } catch (SQLException exception) {
            reportDatabaseError("Could not delete the contact.", exception);
            return;
        }

        clearForm();
        refreshContacts("Contact deleted, but the list could not be refreshed. Reopen the app to reload it.");
    }

    private void handleMissingContact() {
        clearForm();
        if (refreshContacts("The contact no longer exists and the list could not be refreshed.")) {
            formMessage.setText("The contact no longer exists. The list has been refreshed.");
        }
    }

    private boolean refreshContacts(String errorMessage) {
        try {
            contacts.setAll(contactDAO.getAllContacts());
            table.sort();
            return true;
        } catch (SQLException exception) {
            reportDatabaseError(errorMessage, exception);
            return false;
        }
    }

    private void reportDatabaseError(String message, SQLException exception) {
        formMessage.setText(message);
        exception.printStackTrace();
    }

    private VBox labeledField(String text, Control field) {
        Label label = new Label(text);
        label.setLabelFor(field);
        label.getStyleClass().add("field-label");
        field.setMaxWidth(Double.MAX_VALUE);
        return new VBox(6, label, field);
    }

    private <T> TableColumn<Contact, T> column(
            String heading, double minWidth, double prefWidth, Function<Contact, T> getValue) {
        TableColumn<Contact, T> column = new TableColumn<>(heading);
        column.setMinWidth(minWidth);
        column.setPrefWidth(prefWidth);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(getValue.apply(cell.getValue())));
        return column;
    }
}
