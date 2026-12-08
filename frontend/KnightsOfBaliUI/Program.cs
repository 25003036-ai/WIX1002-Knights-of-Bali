// ==================== Program.cs ====================
// Written by Member 4 (C# GUI). Entry point of the desktop application.
// The GUI is a THIN CLIENT: it starts at Welcome (or straight to the Map when
// this PC remembers a user) and every value after that comes from Java.
using System;
using System.Windows.Forms;

namespace KnightsOfBaliUI
{
    internal static class Program
    {
        [STAThread]
        private static void Main()
        {
            // The pages are laid out in fixed 96-dpi pixels (a phone-width
            // column). Declaring the app DPI-unaware lets Windows scale that
            // layout as one image, so text never outgrows its button or cell
            // on a 125%/150% laptop display. SystemAware made every label
            // bigger while every box stayed the same size - that is what made
            // the interface look broken.
            Application.SetHighDpiMode(HighDpiMode.DpiUnaware);
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new AppShell());
        }
    }
}
