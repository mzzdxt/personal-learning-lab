WITH
app_main AS (
    SELECT thread.utid, thread.upid, thread.tid
    FROM slice
    JOIN thread_track ON thread_track.id = slice.track_id
    JOIN thread USING (utid)
    WHERE slice.name = 'SustainLab/ui'
    GROUP BY 1, 2, 3
),
ui_bounds AS (
    SELECT MIN(slice.ts) AS start_ts, MAX(slice.ts + slice.dur) AS end_ts, app_main.utid, app_main.upid
    FROM app_main
    JOIN thread_track USING (utid)
    JOIN slice ON slice.track_id = thread_track.id
    WHERE slice.name = 'SustainLab/ui' AND slice.dur > 0
    GROUP BY app_main.utid, app_main.upid
),
ui_state AS (
    SELECT thread_state.state,
           MIN(ui_bounds.end_ts, thread_state.ts + thread_state.dur)
           - MAX(ui_bounds.start_ts, thread_state.ts) AS overlap_ns
    FROM ui_bounds
    JOIN thread_state USING (utid)
    WHERE thread_state.dur > 0 AND thread_state.ts < ui_bounds.end_ts
      AND thread_state.ts + thread_state.dur > ui_bounds.start_ts
),
app_frames AS (
    SELECT id, jank_type
    FROM actual_frame_timeline_slice
    JOIN ui_bounds USING (upid)
    WHERE dur > 0 AND ts >= ui_bounds.start_ts AND ts < ui_bounds.end_ts
)
SELECT 'main_state_ms' AS metric, state AS category, ROUND(SUM(overlap_ns) / 1e6, 3) AS value
FROM ui_state GROUP BY state
UNION ALL
SELECT 'app_frame_count', jank_type, COUNT(*) FROM app_frames GROUP BY jank_type
UNION ALL
SELECT 'trace_events_lost', name, SUM(value) FROM stats
WHERE (name LIKE '%overrun%' OR name LIKE '%lost%' OR name = 'ftrace_cpu_bytes_read_end')
  AND name != 'ftrace_cpu_bytes_read_end' AND value > 0 GROUP BY name
UNION ALL
SELECT 'cpu_frequency_samples', 'total', COUNT(*) FROM counter JOIN cpu_counter_track
ON counter.track_id = cpu_counter_track.id WHERE cpu_counter_track.name = 'cpufreq';
