UPDATE app.shift_definitions
SET name = 'Buổi sáng',
    start_time = '08:00',
    end_time = '12:00',
    display_order = 1
WHERE UPPER(code) = 'MORNING';

UPDATE app.shift_definitions
SET name = 'Buổi chiều',
    start_time = '13:00',
    end_time = '17:00',
    display_order = 2
WHERE UPPER(code) = 'AFTERNOON';
