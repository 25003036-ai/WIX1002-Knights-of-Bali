// ==================== ApiResult.cs ====================
// Written by Member 4 (C# GUI). A tiny PARSER for the backend's pipe-delimited
// replies - it holds no rules, it only splits text.
//
// The three reply shapes from API_CONTRACT.md:
//   OK|field1|field2...            single-line success
//   line1\nline2...  or EMPTY      list endpoints (leaderboard, spots, events)
//   ERROR|<ExceptionName>|<message> rule broken / bad input
//   FALLBACK|<advice>              AI offline
//
// Lists are split on newlines FIRST and then on '|', because /api/spots emits
// 6 fields for BIN rows and 7 for DIRTY rows, and /api/events puts MaxCap at
// index 4 and the participant Count at index 5.
using System;

namespace KnightsOfBaliUI
{
    public class ApiResult
    {
        public string Raw { get; private set; }
        public string Kind { get; private set; }
        public string[] Fields { get; private set; }
        public string[] Lines { get; private set; }

        public ApiResult(string raw)
        {
            Raw = raw == null ? "" : raw.Trim();
            Lines = SplitLines(Raw);
            Fields = Lines.Length > 0 ? Lines[0].Split('|') : new string[0];
            Kind = Fields.Length > 0 ? Fields[0] : "";
        }

        public bool IsOk { get { return Kind == "OK"; } }
        public bool IsError { get { return Kind == "ERROR"; } }
        public bool IsFallback { get { return Kind == "FALLBACK"; } }
        public bool IsEmpty { get { return Kind == "EMPTY"; } }

        // ERROR|<ExceptionName>|<message>
        // A two-field ERROR (the client-side "cannot connect" line) has no
        // exception name, so the whole tail is the message, not "Unknown error".
        public string ErrorName
        {
            get { return IsError && Fields.Length > 2 ? Fields[1] : ""; }
        }

        public string ErrorMessage
        {
            get
            {
                if (!IsError) { return ""; }
                if (Fields.Length > 2) { return Fields[2]; }
                if (Fields.Length == 2) { return Fields[1]; }
                return "Unknown error";
            }
        }

        // Safe field access: returns "" instead of throwing on short rows.
        public string Field(int index)
        {
            return index >= 0 && index < Fields.Length ? Fields[index] : "";
        }

        public static string[] FieldsOf(string line)
        {
            return line == null ? new string[0] : line.Split('|');
        }

        // Splits on newlines (handling \r\n) and drops blank lines.
        public static string[] SplitLines(string text)
        {
            if (text == null || text.Length == 0)
            {
                return new string[0];
            }
            string[] raw = text.Replace("\r\n", "\n").Replace('\r', '\n').Split('\n');
            int count = 0;
            for (int i = 0; i < raw.Length; i++)
            {
                if (raw[i].Trim().Length > 0) { count++; }
            }
            string[] result = new string[count];
            int next = 0;
            for (int i = 0; i < raw.Length; i++)
            {
                string trimmed = raw[i].Trim();
                if (trimmed.Length > 0)
                {
                    result[next] = trimmed;
                    next++;
                }
            }
            return result;
        }
    }
}
