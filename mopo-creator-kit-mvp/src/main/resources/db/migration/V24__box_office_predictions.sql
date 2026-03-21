-- Box office prediction storage for B2B analytics
CREATE TABLE box_office_prediction (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL,
    prediction_json TEXT NOT NULL,
    predicted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    requested_by BIGINT NOT NULL,
    marketing_budget BIGINT,
    target_markets VARCHAR(500)
);

CREATE INDEX idx_box_office_prediction_movie_id ON box_office_prediction(movie_id);
CREATE INDEX idx_box_office_prediction_requested_by ON box_office_prediction(requested_by);
CREATE INDEX idx_box_office_prediction_predicted_at ON box_office_prediction(predicted_at);
