/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * 
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.export.csv;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;

/**
 * This CSV reader is based on the following description
 * (since there is no formal specification of CSV format yet):
 *  - http://www.creativyst.com/Doc/Articles/CSV/CSV01.htm
 *  - http://tools.ietf.org/html/rfc4180
 *  - http://en.wikipedia.org/wiki/Comma-separated_values
 *  - http://www.csvreader.com/csv_format.php
 *
 * @author Konstantin Chapyuk aka c0nst
 * @url http://www.javenue.info
 * @version 1.0
 * @see javenue.csv.CsvTestCase
 */
public class Csv {
    public static class Reader {
        private static final String impossibleString = "$#%^&*!xyxb$#%&*!^";
        private BufferedReader reader;

        private char delimiter = ';';
        private boolean preserveSpaces = true;
        private boolean ignoreEmptyLines = false;
        private boolean ignoreComments = false;

        public Reader(java.io.Reader reader) { this.reader = new BufferedReader(reader); }

        public List<String> readLine() {
            String line;
            try {
                line = reader.readLine();
            } catch (java.io.IOException e) { throw new IOException(e); }
            if (line == null) return null;
            if (!preserveSpaces) line = removeLeadingSpaces(line);
            if (ignoreComments && line.startsWith("#")) return readLine();
            if (ignoreEmptyLines && line.length() == 0) return readLine();

            List<String> result = new ArrayList<String>();

            while (line != null) {
                String token = "";
                int nextDelimiterIndex = line.indexOf(delimiter);
                int openQuoteIndex = line.indexOf("\"");

                if ((nextDelimiterIndex > openQuoteIndex || nextDelimiterIndex == -1) && openQuoteIndex != -1) {
                    token = line.substring(0, openQuoteIndex + 1);
                    line = markDoubleQuotes(line.substring(openQuoteIndex + 1));

                    int closeQuoteIndex = line.indexOf("\"");

                    while (closeQuoteIndex == -1) {
                        token += line + "\n";
                        try {
                            line = reader.readLine();
                        } catch (java.io.IOException e) { throw new IOException(e); }
                        if (line == null) throw new FormatException("invalid csv: premature end of csv");
                        closeQuoteIndex = line.indexOf("\"");
                    }

                    nextDelimiterIndex = line.indexOf(delimiter, closeQuoteIndex);
                }

                if (nextDelimiterIndex == -1) {
                    token += line;
                    line = null;
                } else {
                    token += line.substring(0, nextDelimiterIndex);
                    line = unmarkDoubleQuotes(line.substring(nextDelimiterIndex + 1, line.length()));
                }

                result.add(unescape(token));
            }

            return result;
        }

        public void close() {
            try {
                reader.close();
            } catch (java.io.IOException e) { throw new IOException(e); }
        }

        private String unescape(String s) {
            String result = s;
            if (!preserveSpaces || result.contains("\"")) result = result.trim();
            if (result.startsWith("\"") ^ result.endsWith("\"")) throw new FormatException("invalid csv: misplaced quote");
            if (result.startsWith("\"")) result = result.substring(1, result.length() - 1);
            result = markDoubleQuotes(result);
            if (result.contains("\"")) throw new FormatException("invalid csv: misplaced quote"); // could this ever happen at all?
            result = unmarkDoubleQuotes(result);
            return result;
        }

        private String unmarkDoubleQuotes(String s) { return s.replace(impossibleString, "\"\""); }
        private String markDoubleQuotes(String s) { return s.replace("\"\"", impossibleString); }

        private String removeLeadingSpaces(String s) { return s.replaceFirst(" +", ""); }

        public Reader delimiter(char delimiter) { this.delimiter = delimiter; return this; }
        public Reader ignoreEmptyLines(boolean ignoreEmptyLines) { this.ignoreEmptyLines = ignoreEmptyLines; return this; }
        public Reader ignoreComments(boolean ignoreComments) { this.ignoreComments = ignoreComments; return this; }
    }


    public static class Exception extends RuntimeException {
		private static final long serialVersionUID = 1L;
		public Exception() { }
        public Exception(String message) { super(message); }
        public Exception(String message, Throwable cause) { super(message, cause); }
        public Exception(Throwable cause) { super(cause); }
    }

    public static class IOException extends Exception {
		private static final long serialVersionUID = 1L;
        public IOException() { }
        public IOException(String message) { super(message); }
        public IOException(String message, Throwable cause) { super(message, cause); }
        public IOException(Throwable cause) { super(cause); }
    }

    public static class FormatException extends Exception {
		private static final long serialVersionUID = 1L;
        public FormatException() { }
        public FormatException(String message) { super(message); }
        public FormatException(String message, Throwable cause) { super(message, cause); }
        public FormatException(Throwable cause) { super(cause); }
    }
}
