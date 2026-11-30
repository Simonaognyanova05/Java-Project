import '@testing-library/jest-dom';

// React Router uses the Encoding API, which is absent from CRA's Jest environment.
const { TextEncoder, TextDecoder } = require('util');
global.TextEncoder = TextEncoder;
global.TextDecoder = TextDecoder;
