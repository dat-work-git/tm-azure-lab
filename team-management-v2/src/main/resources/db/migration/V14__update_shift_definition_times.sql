UPDATE app.shift_definitions
SET start_time = '10:00',
    end_time = '13:00'
WHERE UPPER(code) = 'MORNING';

UPDATE app.shift_definitions
SET start_time = '14:30',
    end_time = '18:00'
WHERE UPPER(code) = 'AFTERNOON';
