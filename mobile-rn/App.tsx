// App.tsx
import React from "react";
import { NavigationContainer } from "@react-navigation/native";
import { createNativeStackNavigator } from "@react-navigation/native-stack";
import { View, Text, TouchableOpacity, StyleSheet, Alert } from "react-native";

type RootProps = {
  authToken?: string;
  userRole?: string;
  apiBase?: string;
};

function DashboardScreen() {
  const onTap = (name: string) => Alert.alert(name, `Open ${name} screen…`);
  return (
    <View style={styles.container}>
      <Text style={styles.header}>Welcome, Student Nurse 👩‍⚕️</Text>

      <TouchableOpacity style={styles.card} onPress={() => onTap("Courses")}>
        <Text style={styles.cardTitle}>My Courses</Text>
        <Text style={styles.cardText}>View enrolled courses and modules</Text>
      </TouchableOpacity>

      <TouchableOpacity style={styles.card} onPress={() => onTap("Return Demo")}>
        <Text style={styles.cardTitle}>Return Demonstrations</Text>
        <Text style={styles.cardText}>Check upcoming skills lab schedules</Text>
      </TouchableOpacity>

      <TouchableOpacity style={styles.card} onPress={() => onTap("Notifications")}>
        <Text style={styles.cardTitle}>Notifications</Text>
        <Text style={styles.cardText}>Duty updates and announcements</Text>
      </TouchableOpacity>
    </View>
  );
}

const Stack = createNativeStackNavigator();

export default function App(props: RootProps) {
  // You can stash these in a context/store if needed
  // console.log('RN initial props:', props.authToken, props.userRole, props.apiBase);

  return (
    <NavigationContainer>
      <Stack.Navigator initialRouteName="Dashboard">
        <Stack.Screen
          name="Dashboard"
          component={DashboardScreen}
          options={{ headerShown: true, title: "Student Dashboard" }}
        />
      </Stack.Navigator>
    </NavigationContainer>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#f8fafc", padding: 20 },
  header: { fontSize: 20, fontWeight: "700", marginBottom: 16 },
  card: {
    backgroundColor: "#fff",
    borderRadius: 14,
    padding: 16,
    marginBottom: 12,
    elevation: 2,
    shadowColor: "#000",
    shadowOpacity: 0.06,
    shadowRadius: 6,
    shadowOffset: { width: 0, height: 3 },
  },
  cardTitle: { fontSize: 16, fontWeight: "600", marginBottom: 4 },
  cardText: { fontSize: 13, color: "#556" },
});
