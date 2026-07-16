{{- define "quick-pulsar.fullname" -}}{{ printf "%s-quick-pulsar" .Release.Name | trunc 63 | trimSuffix "-" }}{{- end -}}
{{- define "quick-pulsar.labels" -}}
app.kubernetes.io/name: quick-pulsar-cluster
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end -}}
