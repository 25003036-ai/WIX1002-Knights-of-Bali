// ==================== EventsPage.cs ====================
// Community cleanups: the list (with seats), Join, Show on map, the
// organizer's create form with a map location, and the daily trash log.
using System;
using System.Drawing;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    public class EventsPage : UserControl, IAppPage
    {
        private static readonly ApiClient Api = new ApiClient();

        public event Action<GeoPoint> ShowOnMapRequested;

        private readonly Label subtitle;
        private readonly DataGridView grid;
        private readonly Button joinButton;
        private readonly Button mapButton;
        private readonly Panel organizerCard;
        private readonly TextBox titleBox;
        private readonly TextBox categoryBox;
        private readonly DateTimePicker datePicker;
        private readonly NumericUpDown capacityBox;
        private readonly ComboBox areaBox;
        private readonly ComboBox trashType;
        private readonly NumericUpDown weightBox;

        private EventModel[] items = new EventModel[0];

        public EventsPage()
        {
            Dock = DockStyle.Fill;
            BackColor = Theme.Paper;

            Panel header = Ui.PageHeader("Events", "Cleanups you can join", out subtitle);

            FlowLayoutPanel column = Ui.Column();

            grid = new DataGridView();
            grid.Width = 360;
            grid.Height = 156;
            grid.ReadOnly = true;
            grid.AllowUserToAddRows = false;
            grid.AllowUserToDeleteRows = false;
            grid.RowHeadersVisible = false;
            grid.AutoSizeColumnsMode = DataGridViewAutoSizeColumnsMode.Fill;
            grid.SelectionMode = DataGridViewSelectionMode.FullRowSelect;
            grid.MultiSelect = false;
            grid.Columns.Add("id", "ID");
            grid.Columns.Add("title", "Cleanup");
            grid.Columns.Add("date", "Date");
            grid.Columns.Add("seats", "Seats");
            grid.Columns.Add("where", "Where");
            grid.Columns[0].FillWeight = 46;
            grid.Columns[1].FillWeight = 100;
            grid.Columns[2].FillWeight = 70;
            grid.Columns[3].FillWeight = 58;
            grid.Columns[4].FillWeight = 88;
            grid.Columns["seats"].DefaultCellStyle.Font = Theme.Numeric(9.5f, FontStyle.Regular);
            grid.Columns["seats"].DefaultCellStyle.Alignment =
                DataGridViewContentAlignment.MiddleCenter;

            FlowLayoutPanel buttons = new FlowLayoutPanel();
            buttons.FlowDirection = FlowDirection.LeftToRight;
            buttons.WrapContents = false;
            buttons.AutoSize = true;
            buttons.Margin = new Padding(0, 4, 0, 10);

            joinButton = Ui.Quiet("Join");
            joinButton.Width = 100;
            joinButton.Height = 34;
            joinButton.Click += Join_Click;

            mapButton = Ui.Quiet("Show on map");
            mapButton.Width = 140;
            mapButton.Height = 34;
            mapButton.Click += Map_Click;

            Button refresh = Ui.Quiet("Refresh");
            refresh.Width = 100;
            refresh.Height = 34;
            refresh.Click += delegate { Reload(); };

            buttons.Controls.Add(joinButton);
            buttons.Controls.Add(mapButton);
            buttons.Controls.Add(refresh);

            // ----- organizer card -----
            organizerCard = Ui.Card();
            organizerCard.Width = 360;

            FlowLayoutPanel organizerForm = new FlowLayoutPanel();
            organizerForm.FlowDirection = FlowDirection.TopDown;
            organizerForm.WrapContents = false;
            organizerForm.AutoSize = true;
            organizerForm.Width = 330;

            organizerForm.Controls.Add(Ui.Heading("New cleanup (organizers)"));

            titleBox = Ui.Input("Title, e.g. Kuta sunrise cleanup");
            titleBox.MaxLength = 60;
            organizerForm.Controls.Add(titleBox);

            categoryBox = Ui.Input("Category, e.g. Beach");
            categoryBox.MaxLength = 30;
            organizerForm.Controls.Add(categoryBox);

            FlowLayoutPanel dateRow = new FlowLayoutPanel();
            dateRow.FlowDirection = FlowDirection.LeftToRight;
            dateRow.WrapContents = false;
            dateRow.AutoSize = true;

            datePicker = new DateTimePicker();
            datePicker.Format = DateTimePickerFormat.Custom;
            datePicker.CustomFormat = "yyyy-MM-dd";
            datePicker.Width = 150;
            datePicker.Font = Theme.Ui(9.5f, FontStyle.Regular);
            datePicker.Margin = new Padding(0, 4, 8, 4);

            capacityBox = new NumericUpDown();
            capacityBox.Minimum = 1;
            capacityBox.Maximum = 500;
            capacityBox.Value = 20;
            capacityBox.Width = 70;
            capacityBox.Margin = new Padding(0, 4, 0, 4);

            dateRow.Controls.Add(datePicker);
            dateRow.Controls.Add(capacityBox);
            organizerForm.Controls.Add(dateRow);

            FlowLayoutPanel areaRow = new FlowLayoutPanel();
            areaRow.FlowDirection = FlowDirection.LeftToRight;
            areaRow.WrapContents = false;
            areaRow.AutoSize = true;

            areaBox = new ComboBox();
            areaBox.DropDownStyle = ComboBoxStyle.DropDownList;
            areaBox.Width = 150;
            areaBox.Items.AddRange(BaliAreas.AllNames());
            areaBox.SelectedIndex = 0;
            areaBox.Margin = new Padding(0, 6, 8, 4);

            Button create = Ui.Quiet("Create event");
            create.Height = 30;
            create.Width = 150;
            create.Margin = new Padding(0, 6, 0, 4);
            create.Click += Create_Click;

            areaRow.Controls.Add(areaBox);
            areaRow.Controls.Add(create);
            organizerForm.Controls.Add(areaRow);

            organizerCard.Controls.Add(organizerForm);

            // ----- trash log card -----
            Panel trashCard = Ui.Card();
            trashCard.Width = 360;

            FlowLayoutPanel trashForm = new FlowLayoutPanel();
            trashForm.FlowDirection = FlowDirection.TopDown;
            trashForm.WrapContents = false;
            trashForm.AutoSize = true;
            trashForm.Width = 330;

            trashForm.Controls.Add(Ui.Heading("Log trash collected"));

            FlowLayoutPanel trashRow = new FlowLayoutPanel();
            trashRow.FlowDirection = FlowDirection.LeftToRight;
            trashRow.WrapContents = false;
            trashRow.AutoSize = true;

            trashType = new ComboBox();
            trashType.DropDownStyle = ComboBoxStyle.DropDownList;
            trashType.Width = 130;
            trashType.Items.AddRange(new object[] { "Plastic", "Organic", "Paper", "Glass", "Metal", "General" });
            trashType.SelectedIndex = 0;
            trashType.Margin = new Padding(0, 6, 8, 4);

            weightBox = new NumericUpDown();
            weightBox.DecimalPlaces = 1;
            weightBox.Increment = 0.5m;
            weightBox.Minimum = 0.1m;
            weightBox.Maximum = 500m;
            weightBox.Value = 1m;
            weightBox.Width = 70;
            weightBox.Margin = new Padding(0, 6, 8, 4);

            Button logButton = Ui.Quiet("Log kg");
            logButton.Height = 30;
            logButton.Width = 100;
            logButton.Margin = new Padding(0, 6, 0, 4);
            logButton.Click += Log_Click;

            trashRow.Controls.Add(trashType);
            trashRow.Controls.Add(weightBox);
            trashRow.Controls.Add(logButton);
            trashForm.Controls.Add(trashRow);
            trashCard.Controls.Add(trashForm);

            Label note = Ui.Muted("Seats come from Java; joining twice or a full event shows the backend's own exception message.");
            note.MaximumSize = new Size(340, 0);

            column.Controls.Add(grid);
            column.Controls.Add(buttons);
            column.Controls.Add(organizerCard);
            column.Controls.Add(trashCard);
            column.Controls.Add(note);

            Controls.Add(column);
            Controls.Add(header);

            joinButton.Enabled = false;
            mapButton.Enabled = false;
            grid.SelectionChanged += delegate
            {
                EventModel chosen = Selected();
                joinButton.Enabled = chosen != null && !chosen.IsFull;
                mapButton.Enabled = chosen != null;
            };
        }

        public void OnPageShown()
        {
            Session.Refresh();
            subtitle.Text = Session.Name + "  -  " + Session.Role;
            // A signed-out volunteer should not stare at a dead form: the card
            // only appears for the role that can actually use it.
            organizerCard.Visible = Session.IsOrganizer;
            Reload();
        }

        public void Reload()
        {
            items = EventLine.ParseAll(Api.GetEvents());
            grid.Rows.Clear();
            for (int i = 0; i < items.Length; i++)
            {
                EventModel item = items[i];
                string where = item.HasLocation ? BaliAreas.NearestAreaName(item.Location) : "-";
                grid.Rows.Add(item.EventId, item.Title, item.Date, item.SeatsText, where);
            }
            // Shrink to the data: an empty events list should not be a big
            // white rectangle on the page.
            grid.Height = 42 + grid.Rows.Count * 38 + 2;
        }

        private EventModel Selected()
        {
            if (grid.SelectedRows.Count == 0) { return null; }
            int index = grid.SelectedRows[0].Index;
            if (index < 0 || index >= items.Length) { return null; }
            return items[index];
        }

        private void Join_Click(object sender, EventArgs e)
        {
            EventModel item = Selected();
            if (item == null) { return; }

            ApiResult result = new ApiResult(Api.JoinEvent(Session.Token, item.EventId));
            if (!result.IsOk)
            {
                if (!Session.NotifyIfSessionExpired(result))
                {
                    MessageBox.Show(result.ErrorMessage, "Knights of Bali",
                        MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                return;
            }
            MessageBox.Show(result.Field(1), "Knights of Bali",
                MessageBoxButtons.OK, MessageBoxIcon.Information);
            Session.Refresh();
            Reload();
        }

        private void Map_Click(object sender, EventArgs e)
        {
            EventModel item = Selected();
            if (item == null) { return; }
            if (!item.HasLocation)
            {
                MessageBox.Show("This event has no location yet.", "Knights of Bali",
                    MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }
            if (ShowOnMapRequested != null) { ShowOnMapRequested(item.Location); }
        }

        private void Create_Click(object sender, EventArgs e)
        {
            string title = titleBox.Text.Trim();
            string category = categoryBox.Text.Trim();
            if (title.Length == 0 || category.Length == 0)
            {
                MessageBox.Show("Title and category are required.", "Knights of Bali",
                    MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }

            GeoPoint point = BaliAreas.ApproximatePointFor(areaBox.SelectedItem == null
                ? "" : areaBox.SelectedItem.ToString());

            ApiResult result = new ApiResult(Api.CreateEvent(Session.Token, title, category,
                datePicker.Value.ToString("yyyy-MM-dd"), (int)capacityBox.Value, point));
            if (!result.IsOk)
            {
                if (!Session.NotifyIfSessionExpired(result))
                {
                    MessageBox.Show(result.ErrorMessage, "Knights of Bali",
                        MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                return;
            }

            titleBox.Clear();
            categoryBox.Clear();
            Session.Refresh();
            Reload();
        }

        private void Log_Click(object sender, EventArgs e)
        {
            EventModel item = Selected();
            string eventId = item == null ? "NONE" : item.EventId;

            ApiResult result = new ApiResult(Api.LogTrash(Session.Token, eventId,
                trashType.SelectedItem.ToString(), (double)weightBox.Value));
            if (!result.IsOk)
            {
                if (!Session.NotifyIfSessionExpired(result))
                {
                    MessageBox.Show(result.ErrorMessage, "Knights of Bali",
                        MessageBoxButtons.OK, MessageBoxIcon.Warning);
                }
                return;
            }

            MessageBox.Show("Logged. Now " + result.Field(1) + " points, Level "
                    + result.Field(2) + ", " + result.Field(3),
                "Knights of Bali", MessageBoxButtons.OK, MessageBoxIcon.Information);
            Session.Refresh();
        }
    }
}
