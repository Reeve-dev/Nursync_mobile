// index.js (or index.ts)
import { AppRegistry } from 'react-native';
import App from './App'; // your navigator + screens

// Pass initialProps through
const Root = (props) => <App {...props} />;
AppRegistry.registerComponent('NurSyncMobile', () => App);
